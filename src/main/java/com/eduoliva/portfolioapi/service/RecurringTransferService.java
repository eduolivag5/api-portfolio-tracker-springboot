package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.RecurringTransferRequest;
import com.eduoliva.portfolioapi.dto.RecurringTransferResponse;
import com.eduoliva.portfolioapi.dto.TransferResponse;
import com.eduoliva.portfolioapi.dto.UpcomingTransferResponse;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.entity.RecurringTransfer;
import com.eduoliva.portfolioapi.entity.Transfer;
import com.eduoliva.portfolioapi.exception.BusinessException;
import com.eduoliva.portfolioapi.exception.ResourceNotFoundException;
import com.eduoliva.portfolioapi.repository.RecurringTransferRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Traspasos fijos entre cuentas propias: como los recurrentes, pero generan traspasos en lugar de movimientos. */
@Service
@RequiredArgsConstructor
@Transactional
public class RecurringTransferService {

    private final RecurringTransferRepository recurringRepository;
    private final TransferService transferService;
    private final AccountService accountService;
    private final AccountBalanceService balanceService;

    @Transactional(readOnly = true)
    public List<RecurringTransferResponse> findAll() {
        return recurringRepository.findAllByOrderByIdAsc().stream().map(RecurringTransferResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public RecurringTransferResponse findById(Long id) {
        return RecurringTransferResponse.from(getEntity(id));
    }

    public RecurringTransferResponse create(RecurringTransferRequest request) {
        RecurringTransfer recurring = new RecurringTransfer();
        apply(recurring, request);
        recurringRepository.save(recurring);
        if (request.fromTransferId() != null) {
            linkFirst(recurring, request.fromTransferId());
        }
        reschedule(recurring);
        generateNow(recurring);
        return RecurringTransferResponse.from(recurring);
    }

    public RecurringTransferResponse update(Long id, RecurringTransferRequest request) {
        RecurringTransfer recurring = getEntity(id);
        boolean wasActive = recurring.isActive();
        boolean scheduleChanged = recurring.getFrequency() != request.frequency()
                || !recurring.getStartDate().equals(request.startDate())
                || !Objects.equals(recurring.getEndDate(), request.endDate());
        apply(recurring, request);
        if (scheduleChanged || (!wasActive && recurring.isActive())) {
            reschedule(recurring);
            generateNow(recurring);
        }
        return RecurringTransferResponse.from(recurring);
    }

    /** Los traspasos que ya genero se conservan. */
    public void delete(Long id) {
        recurringRepository.delete(getEntity(id));
    }

    /** Genera los traspasos vencidos hasta hoy, tambien los de dias en que la aplicacion no estuvo en marcha. */
    public List<TransferResponse> generateDue() {
        LocalDate today = LocalDate.now();
        List<TransferResponse> generated = new ArrayList<>();
        List<Account> touched = new ArrayList<>();
        for (RecurringTransfer r : recurringRepository.findDueForUpdate(today)) {
            if (r.getFromAccount() == null || r.getToAccount() == null) {
                // Se borro una de las cuentas: ya no tiene adonde ir
                r.setActive(false);
                continue;
            }
            generate(r, today, generated, touched);
        }
        balanceService.recalculate(touched.toArray(Account[]::new));
        return generated;
    }

    /** Si al crearlo o cambiarle las fechas le toca hoy, se apunta ya (si no, no apareceria hasta la noche). */
    private void generateNow(RecurringTransfer recurring) {
        if (!recurring.isActive() || recurring.getFromAccount() == null || recurring.getToAccount() == null) {
            return;
        }
        List<Account> touched = new ArrayList<>();
        generate(recurring, LocalDate.now(), new ArrayList<>(), touched);
        balanceService.recalculate(touched.toArray(Account[]::new));
    }

    private void generate(RecurringTransfer r, LocalDate today, List<TransferResponse> generated, List<Account> touched) {
        while (r.getNextDate() != null && !r.getNextDate().isAfter(today)) {
            LocalDate date = r.getNextDate();
            Transfer transfer = transferService.createGenerated(r, date);
            touched.add(transfer.getFromAccount());
            touched.add(transfer.getToAccount());
            generated.add(TransferResponse.from(transfer));
            r.setLastGeneratedDate(date);
            r.setNextDate(r.occurrenceOnOrAfter(date.plusDays(1)));
        }
    }

    /** Traspasos previstos desde hoy hasta dentro de N dias. */
    @Transactional(readOnly = true)
    public List<UpcomingTransferResponse> upcoming(int days) {
        LocalDate limit = LocalDate.now().plusDays(days);
        List<UpcomingTransferResponse> result = new ArrayList<>();
        for (RecurringTransfer r : recurringRepository.findByActiveTrueAndNextDateNotNull()) {
            if (r.getFromAccount() == null || r.getToAccount() == null) {
                continue;
            }
            LocalDate date = r.getNextDate();
            while (date != null && !date.isAfter(limit)) {
                result.add(UpcomingTransferResponse.from(r, date));
                date = r.occurrenceOnOrAfter(date.plusDays(1));
            }
        }
        result.sort(Comparator.comparing(UpcomingTransferResponse::date));
        return result;
    }

    /** Vincula un traspaso ya apuntado como la primera repeticion: no se vuelve a generar en su fecha. */
    private void linkFirst(RecurringTransfer recurring, Long transferId) {
        Transfer transfer = transferService.getEntityForUpdate(transferId);
        if (transfer.getRecurringTransfer() != null) {
            throw new BusinessException("Ese traspaso ya pertenece a otro traspaso fijo");
        }
        transfer.setRecurringTransfer(recurring);
        recurring.setLastGeneratedDate(transfer.getTransferDate());
    }

    /** Situa la proxima fecha en hoy o despues: no se generan traspasos de fechas pasadas ni ya generadas. */
    private static void reschedule(RecurringTransfer recurring) {
        LocalDate from = LocalDate.now();
        LocalDate last = recurring.getLastGeneratedDate();
        if (last != null && !last.isBefore(from)) {
            from = last.plusDays(1);
        }
        recurring.setNextDate(recurring.occurrenceOnOrAfter(from));
    }

    private RecurringTransfer getEntity(Long id) {
        return recurringRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Traspaso fijo", id));
    }

    private void apply(RecurringTransfer recurring, RecurringTransferRequest request) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new BusinessException("La cuenta de origen y la de destino deben ser distintas");
        }
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new BusinessException("endDate no puede ser anterior a startDate");
        }
        recurring.setFromAccount(accountService.getEntity(request.fromAccountId()));
        recurring.setToAccount(accountService.getEntity(request.toAccountId()));
        recurring.setAmount(request.amount());
        recurring.setDescription(request.description() != null && !request.description().isBlank() ? request.description().trim() : null);
        recurring.setFrequency(request.frequency());
        recurring.setStartDate(request.startDate());
        recurring.setEndDate(request.endDate());
        if (request.active() != null) {
            recurring.setActive(request.active());
        }
        recurring.setNotes(request.notes());
    }
}
