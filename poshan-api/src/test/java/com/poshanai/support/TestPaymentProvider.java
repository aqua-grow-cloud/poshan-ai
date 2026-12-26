package com.poshanai.support;

import com.poshanai.payment.PaymentProvider;
import com.poshanai.platform.ExternalServiceException;
import java.util.Currency;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * Behaves like a real provider: the same key never moves money twice. The payment method decides what happens:
 * {@code test-declined}, {@code test-action}, {@code test-unreachable}, or {@code test-lost-answer} when the money is
 * taken but the answer gets lost once.
 */
@Component
@Primary
public class TestPaymentProvider implements PaymentProvider {

    private final Map<String, Integer> taken = new ConcurrentHashMap<>();
    private final Map<String, Integer> returned = new ConcurrentHashMap<>();
    private final Set<String> confirmed = ConcurrentHashMap.newKeySet();
    private final Set<String> cancelled = ConcurrentHashMap.newKeySet();
    private final Set<String> currencies = ConcurrentHashMap.newKeySet();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile boolean customerConfirms;
    private volatile boolean reachable = true;

    @Override
    public Answer charge(String key, int amountCents, Currency currency, String paymentMethod) {
        calls.incrementAndGet();
        requireReachable();
        currencies.add(currency.getCurrencyCode());
        if (taken.containsKey(key)) {
            return new Answer(Outcome.SUCCEEDED, null);
        }
        switch (paymentMethod) {
            case "test-declined" -> {
                return new Answer(Outcome.DECLINED, null);
            }
            case "test-action" -> {
                return new Answer(Outcome.ACTION_REQUIRED, "https://bank.example/" + key);
            }
            case "test-unreachable" -> throw new ExternalServiceException("no answer");
            case "test-lost-answer" -> {
                taken.put(key, amountCents);
                throw new ExternalServiceException("the answer got lost");
            }
            default -> {
                taken.put(key, amountCents);
                return new Answer(Outcome.SUCCEEDED, null);
            }
        }
    }

    @Override
    public Answer find(String key) {
        requireReachable();
        if (customerConfirms && !cancelled.contains(key)) {
            confirmed.add(key);
        }
        return confirmed.contains(key) || taken.containsKey(key)
                ? new Answer(Outcome.SUCCEEDED, null)
                : new Answer(Outcome.ACTION_REQUIRED, "https://bank.example/" + key);
    }

    @Override
    public Answer cancel(String key) {
        requireReachable();
        if (taken.containsKey(key) || confirmed.contains(key)) {
            return new Answer(Outcome.SUCCEEDED, null);
        }
        cancelled.add(key);
        return new Answer(Outcome.DECLINED, null);
    }

    @Override
    public void refund(String key, String chargeKey, int amountCents) {
        requireReachable();
        returned.put(key, amountCents);
    }

    /** The currencies money was asked for in. */
    public Set<String> currencies() {
        return Set.copyOf(currencies);
    }

    public void clear() {
        taken.clear();
        returned.clear();
        confirmed.clear();
        cancelled.clear();
        currencies.clear();
        calls.set(0);
        customerConfirms = false;
        reachable = true;
    }

    public void customerConfirms() {
        customerConfirms = true;
    }

    public void reachable(boolean reachable) {
        this.reachable = reachable;
    }

    public int takenCents() {
        return taken.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int returnedCents() {
        return returned.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int calls() {
        return calls.get();
    }

    private void requireReachable() {
        if (!reachable) {
            throw new ExternalServiceException("no answer");
        }
    }
}
