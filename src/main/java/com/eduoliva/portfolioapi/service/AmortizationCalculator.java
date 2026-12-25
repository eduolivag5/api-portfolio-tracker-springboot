package com.eduoliva.portfolioapi.service;

import com.eduoliva.portfolioapi.dto.AmortizationResponse;
import com.eduoliva.portfolioapi.dto.AmortizationResponse.Payment;
import com.eduoliva.portfolioapi.entity.Account;
import com.eduoliva.portfolioapi.exception.BusinessException;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Calcula las cuotas pendientes de un prestamo desde su saldo actual, con la primera cuota dentro de un mes. */
final class AmortizationCalculator {

    private static final int MAX_PAYMENTS = 1200;

    private AmortizationCalculator() {
    }

    static AmortizationResponse calculate(Account account, LocalDate today) {
        BigDecimal balance = account.getCurrentBalance();
        if (balance.signum() <= 0) {
            return new AmortizationResponse(account.getId(), balance, account.getMonthlyPayment(), 0,
                    BigDecimal.ZERO, null, account.getCurrency(), List.of());
        }
        BigDecimal rate = account.getAnnualInterestRate().divide(BigDecimal.valueOf(1200), MathContext.DECIMAL64);

        // Sin cuota indicada, se reparte la deuda entre los meses que quedan hasta el vencimiento
        boolean fixedTerm = account.getMonthlyPayment() == null;
        int maxPayments = fixedTerm ? monthsUntil(today, account.getMaturityDate()) : MAX_PAYMENTS;
        BigDecimal payment = fixedTerm ? constantPayment(balance, rate, maxPayments) : account.getMonthlyPayment();

        List<Payment> schedule = new ArrayList<>();
        BigDecimal remaining = balance;
        BigDecimal totalInterest = BigDecimal.ZERO;
        while (remaining.signum() > 0) {
            int number = schedule.size() + 1;
            BigDecimal interest = remaining.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            if (!fixedTerm && (payment.compareTo(interest) <= 0 || number > MAX_PAYMENTS)) {
                throw new BusinessException("La cuota mensual es demasiado baja para llegar a pagar el prestamo");
            }
            BigDecimal due = remaining.add(interest);
            // La ultima cuota absorbe el redondeo
            boolean last = payment.compareTo(due) >= 0 || (fixedTerm && number == maxPayments);
            BigDecimal paid = last ? due : payment;
            BigDecimal principal = paid.subtract(interest);
            remaining = remaining.subtract(principal);
            totalInterest = totalInterest.add(interest);
            schedule.add(new Payment(number, today.plusMonths(number), paid, interest, principal, remaining));
        }
        return new AmortizationResponse(account.getId(), balance, payment, schedule.size(), totalInterest,
                schedule.getLast().date(), account.getCurrency(), schedule);
    }

    private static int monthsUntil(LocalDate today, LocalDate maturity) {
        if (!maturity.isAfter(today)) {
            throw new BusinessException("El prestamo ya ha vencido y tiene saldo pendiente: actualiza maturityDate o indica monthlyPayment");
        }
        long months = ChronoUnit.MONTHS.between(today, maturity);
        if (today.plusMonths(months).isBefore(maturity)) {
            months++;
        }
        if (months > MAX_PAYMENTS) {
            throw new BusinessException("El vencimiento del prestamo es demasiado lejano");
        }
        return (int) months;
    }

    private static BigDecimal constantPayment(BigDecimal balance, BigDecimal rate, int payments) {
        if (rate.signum() == 0) {
            return balance.divide(BigDecimal.valueOf(payments), 2, RoundingMode.HALF_UP);
        }
        BigDecimal growth = BigDecimal.ONE.add(rate).pow(payments, MathContext.DECIMAL64);
        return balance.multiply(rate).multiply(growth)
                .divide(growth.subtract(BigDecimal.ONE), 2, RoundingMode.HALF_UP);
    }
}
