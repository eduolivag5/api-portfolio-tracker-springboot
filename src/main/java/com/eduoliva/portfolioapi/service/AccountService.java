package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.AccountRequest;
import com.eduoliva.portfolioapi.dto.AccountResponse;
import com.eduoliva.portfolioapi.dto.AmortizationResponse;
import com.eduoliva.portfolioapi.dto.BalanceSnapshotResponse;
import com.eduoliva.portfolioapi.dto.BalanceUpdateRequest;
import com.eduoliva.portfolioapi.dto.InterestEstimateResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.AccountBalanceSnapshot;
import com.eduoliva.portfolioapi.entity.enums.AccountType;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.AccountBalanceSnapshotRepository;
import com.eduoliva.portfolioapi.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class AccountService {

    private final AccountRepository accountRepository;
    private final AccountBalanceSnapshotRepository snapshotRepository;
    private final ExchangeRateService exchangeRateService;
    private final AccountBalanceService balanceService;

    @Transactional(readOnly = true)
    public List<AccountResponse> findAll(boolean onlyActive) {
        List<Account> accounts = onlyActive
                ? accountRepository.findByActiveTrueOrderByNameAsc()
                : accountRepository.findAllByOrderByNameAsc();
        return accounts.stream().map(AccountResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse findById(Long id) {
        return AccountResponse.from(getEntity(id));
    }

    /** Suma de saldos de cuentas activas (solo tu parte de las compartidas), en la moneda base. Las deudas restan. */
    @Transactional(readOnly = true)
    public BigDecimal totalBalance() {
        CurrencyConverter converter = exchangeRateService.converter();
        return accountRepository.findByActiveTrueOrderByNameAsc().stream()
                .map(a -> converter.toBase(a.ownedShare(a.getSignedBalance()), a.getCurrency(), LocalDate.now()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    /** Intereses brutos estimados con el saldo y el tipo actuales (interes simple). */
    @Transactional(readOnly = true)
    public InterestEstimateResponse interestEstimate(Long id) {
        Account account = getEntity(id);
        BigDecimal rate = account.getAnnualInterestRate();
        if (account.getType().isLiability() || rate == null) {
            throw new BusinessException("La cuenta " + account.getName() + " no genera intereses");
        }
        BigDecimal balance = account.getCurrentBalance();
        BigDecimal yearly = balance.multiply(rate).movePointLeft(2);
        BigDecimal perPayment = account.getInterestFrequency() != null
                ? yearly.divide(account.getInterestFrequency().timesPerYear(), 2, RoundingMode.HALF_UP)
                : null;
        BigDecimal atMaturity = null;
        if (account.getOpeningDate() != null && account.getMaturityDate() != null) {
            BigDecimal principal = account.getInitialAmount() != null ? account.getInitialAmount() : balance;
            long days = ChronoUnit.DAYS.between(account.getOpeningDate(), account.getMaturityDate());
            atMaturity = principal.multiply(rate).multiply(BigDecimal.valueOf(days))
                    .divide(BigDecimal.valueOf(36500), 2, RoundingMode.HALF_UP);
        }
        return new InterestEstimateResponse(id, balance, rate, yearly.setScale(2, RoundingMode.HALF_UP),
                yearly.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_UP), perPayment, atMaturity,
                account.getCurrency());
    }

    /** Cuotas que quedan por pagar de un prestamo o hipoteca. */
    @Transactional(readOnly = true)
    public AmortizationResponse amortization(Long id) {
        Account account = getEntity(id);
        if (!account.getType().isAmortizable()) {
            throw new BusinessException("La cuenta " + account.getName() + " no es un prestamo ni una hipoteca");
        }
        return AmortizationCalculator.calculate(account, LocalDate.now());
    }

    public AccountResponse create(AccountRequest request) {
        if (accountRepository.existsByNameIgnoreCase(request.name())) {
            throw new BusinessException("Ya existe una cuenta con el nombre " + request.name());
        }
        Account account = new Account();
        apply(account, request);
        account = accountRepository.save(account);
        recordSnapshot(account, request.currentBalance(), LocalDate.now(), "Saldo inicial");
        return AccountResponse.from(account);
    }

    public AccountResponse update(Long id, AccountRequest request) {
        Account account = getEntity(id);
        if (accountRepository.existsByNameIgnoreCaseAndIdNot(request.name(), id)) {
            throw new BusinessException("Ya existe una cuenta con el nombre " + request.name());
        }
        boolean balanceChanged = account.getCurrentBalance().compareTo(request.currentBalance()) != 0;
        apply(account, request);
        if (balanceChanged) {
            recordSnapshot(account, request.currentBalance(), LocalDate.now(), null);
        }
        return AccountResponse.from(account);
    }

    /** Guarda el saldo en el historico. El saldo actual sera este mas los movimientos y traspasos posteriores. */
    public BalanceSnapshotResponse updateBalance(Long id, BalanceUpdateRequest request) {
        Account account = getEntity(id);
        if (account.getType().isAmortizable() && request.balance().signum() < 0) {
            throw new BusinessException("El saldo de un prestamo es lo pendiente de pagar y debe ser positivo");
        }
        LocalDate date = request.date() != null ? request.date() : LocalDate.now();
        AccountBalanceSnapshot snapshot = recordSnapshot(account, request.balance(), date, request.notes());
        // El saldo actual parte del ultimo saldo anotado y suma los movimientos posteriores
        balanceService.recalculate(account);
        return BalanceSnapshotResponse.from(snapshot);
    }

    @Transactional(readOnly = true)
    public List<BalanceSnapshotResponse> history(Long id, LocalDate from, LocalDate to) {
        getEntity(id);
        List<AccountBalanceSnapshot> snapshots = (from != null || to != null)
                ? snapshotRepository.findByAccountIdAndSnapshotDateBetweenOrderBySnapshotDateAsc(
                        id, from != null ? from : LocalDate.of(1900, 1, 1), to != null ? to : LocalDate.now())
                : snapshotRepository.findByAccountIdOrderBySnapshotDateAsc(id);
        return snapshots.stream().map(BalanceSnapshotResponse::from).toList();
    }

    public void delete(Long id) {
        accountRepository.delete(getEntity(id));
    }

    Account getEntity(Long id) {
        return accountRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Cuenta", id));
    }

    private AccountBalanceSnapshot recordSnapshot(Account account, BigDecimal balance, LocalDate date, String notes) {
        AccountBalanceSnapshot snapshot = snapshotRepository.findByAccountIdAndSnapshotDate(account.getId(), date)
                .orElseGet(() -> {
                    AccountBalanceSnapshot s = new AccountBalanceSnapshot();
                    s.setAccount(account);
                    s.setSnapshotDate(date);
                    return s;
                });
        snapshot.setBalance(balance);
        if (notes != null) {
            snapshot.setNotes(notes);
        }
        return snapshotRepository.save(snapshot);
    }

    private void validateProduct(AccountRequest request) {
        AccountType type = request.type();
        boolean needsRate = type == AccountType.REMUNERATED || type == AccountType.DEPOSIT || type == AccountType.HOUSING
                || type.isAmortizable();
        if (needsRate && request.annualInterestRate() == null) {
            throw new BusinessException("annualInterestRate es obligatorio en cuentas de tipo " + type);
        }
        if (type == AccountType.DEPOSIT && request.maturityDate() == null) {
            throw new BusinessException("maturityDate es obligatorio en depositos");
        }
        if (type.isAmortizable() && request.monthlyPayment() == null && request.maturityDate() == null) {
            throw new BusinessException("Indica monthlyPayment o maturityDate en prestamos e hipotecas");
        }
        if (type.isAmortizable() && request.currentBalance().signum() < 0) {
            throw new BusinessException("El saldo de un prestamo es lo pendiente de pagar y debe ser positivo");
        }
        if (request.openingDate() != null && request.maturityDate() != null
                && !request.maturityDate().isAfter(request.openingDate())) {
            throw new BusinessException("maturityDate debe ser posterior a openingDate");
        }
    }

    private void apply(Account account, AccountRequest request) {
        validateProduct(request);
        account.setName(request.name().trim());
        account.setType(request.type());
        account.setInstitution(request.institution());
        if (request.currency() != null) {
            account.setCurrency(request.currency());
        }
        account.setCurrentBalance(request.currentBalance());
        if (request.active() != null) {
            account.setActive(request.active());
        }
        account.setAnnualInterestRate(request.annualInterestRate());
        account.setInterestFrequency(request.interestFrequency());
        account.setInitialAmount(request.initialAmount());
        account.setOpeningDate(request.openingDate());
        account.setMaturityDate(request.maturityDate());
        account.setMonthlyPayment(request.monthlyPayment());
        account.setNotes(request.notes());
        account.setOwnershipPercent(request.ownershipPercent() == null
                || request.ownershipPercent().compareTo(BigDecimal.valueOf(100)) == 0 ? null : request.ownershipPercent());
        account.setWalletCardName(walletCardName(account, request.walletCardName()));
    }

    /** Tarjeta de Cartera sin espacios de mas (null si no hay); dos cuentas no pueden tener la misma. */
    private String walletCardName(Account account, String requested) {
        if (requested == null || requested.isBlank()) {
            return null;
        }
        String card = requested.trim().replaceAll("\\s+", " ");
        String key = WalletCards.normalize(card);
        accountRepository.findAll().stream()
                .filter(other -> !other.getId().equals(account.getId()) && other.getWalletCardName() != null)
                .filter(other -> WalletCards.normalize(other.getWalletCardName()).equals(key))
                .findFirst()
                .ifPresent(other -> {
                    throw new BusinessException("La tarjeta \"" + card + "\" ya está asociada a la cuenta " + other.getName());
                });
        return card;
    }
}
