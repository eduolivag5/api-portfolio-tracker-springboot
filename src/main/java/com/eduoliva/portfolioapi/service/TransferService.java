package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.TransferRequest;
import com.eduoliva.portfolioapi.dto.TransferResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import com.eduoliva.portfolioapi.entity.Transfer;
import com.eduoliva.portfolioapi.entity.enums.PaymentMethod;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.TransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class TransferService {

    private final TransferRepository transferRepository;
    private final AccountService accountService;
    private final ExchangeRateService exchangeRateService;
    private final AccountBalanceService balanceService;

    @Transactional(readOnly = true)
    public List<TransferResponse> search(LocalDate from, LocalDate to, Long accountId) {
        Specification<Transfer> spec = (root, query, cb) -> cb.conjunction();
        if (from != null) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("transferDate"), from));
        }
        if (to != null) {
            spec = spec.and((root, query, cb) -> cb.lessThanOrEqualTo(root.get("transferDate"), to));
        }
        if (accountId != null) {
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.equal(root.get("fromAccount").get("id"), accountId),
                    cb.equal(root.get("toAccount").get("id"), accountId)));
        }
        Sort sort = Sort.by(Sort.Order.desc("transferDate"), Sort.Order.desc("id"));
        return transferRepository.findAll(spec, sort).stream().map(TransferResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TransferResponse findById(Long id) {
        return TransferResponse.from(getEntity(id));
    }

    public TransferResponse create(TransferRequest request) {
        Transfer transfer = new Transfer();
        apply(transfer, request);
        transferRepository.save(transfer);
        balanceService.recalculate(transfer.getFromAccount(), transfer.getToAccount());
        return TransferResponse.from(transfer);
    }

    /** Traspaso generado por un traspaso fijo. Los saldos los recalcula quien lo llama, una vez para todos. */
    Transfer createGenerated(RecurringTransfer recurring, LocalDate date) {
        Transfer transfer = new Transfer();
        apply(transfer, new TransferRequest(recurring.getFromAccount().getId(), recurring.getToAccount().getId(),
                recurring.getAmount(), null, PaymentMethod.TRANSFER, date, recurring.getDescription(), null));
        transfer.setRecurringTransfer(recurring);
        return transferRepository.save(transfer);
    }

    Transfer getEntityForUpdate(Long id) {
        return getEntity(id);
    }

    public TransferResponse update(Long id, TransferRequest request) {
        Transfer transfer = getEntity(id);
        Account previousFrom = transfer.getFromAccount();
        Account previousTo = transfer.getToAccount();
        apply(transfer, request);
        balanceService.recalculate(previousFrom, previousTo, transfer.getFromAccount(), transfer.getToAccount());
        return TransferResponse.from(transfer);
    }

    public void delete(Long id) {
        Transfer transfer = getEntity(id);
        transferRepository.delete(transfer);
        balanceService.recalculate(transfer.getFromAccount(), transfer.getToAccount());
    }

    private Transfer getEntity(Long id) {
        return transferRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Traspaso", id));
    }

    private void apply(Transfer transfer, TransferRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new BusinessException("La cuenta de origen y la de destino deben ser distintas");
        }
        Account from = accountService.getEntity(request.fromAccountId());
        Account to = accountService.getEntity(request.toAccountId());
        transfer.setReceivedAmount(receivedAmount(request, from.getCurrency(), to.getCurrency()));
        transfer.setFromAccount(from);
        transfer.setToAccount(to);
        transfer.setAmount(request.amount());
        transfer.setCurrency(from.getCurrency());
        transfer.setReceivedCurrency(to.getCurrency());
        transfer.setMethod(request.method() != null ? request.method() : PaymentMethod.TRANSFER);
        transfer.setTransferDate(request.transferDate());
        transfer.setDescription(request.description());
        transfer.setNotes(request.notes());
    }

    private BigDecimal receivedAmount(TransferRequest request, String from, String to) {
        if (from.equals(to)) {
            if (request.receivedAmount() != null && request.receivedAmount().compareTo(request.amount()) != 0) {
                throw new BusinessException("Con la misma moneda, receivedAmount debe ser igual que amount. "
                        + "Registra las comisiones como un gasto aparte");
            }
            return request.amount();
        }
        return request.receivedAmount() != null
                ? request.receivedAmount()
                : exchangeRateService.converter().convert(request.amount(), from, to, request.transferDate())
                        .setScale(2, RoundingMode.HALF_UP);
    }
}
