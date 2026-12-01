package com.talentOS.talentos.common.tenant;

import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * Explicit, scoped permission to work across ALL tenants ("root"), for the few flows that must run
 * before anyone is logged in: login, registration, token refresh and logout.
 *
 * <p>Root is never the default. Without a logged-in tenant member and without this explicit scope,
 * the resolver returns a "no tenant" marker that matches no rows (fail closed). That matters for
 * future background work (@Async, RabbitMQ consumers): forgetting the tenant there yields nothing,
 * instead of every tenant's data.
 *
 * <p>IMPORTANT: Hibernate decides the tenant when a Session opens, i.e. when the transaction starts.
 * Enter root scope BEFORE calling the @Transactional method (in the controller), never inside it.
 *
 * <p>A ThreadLocal, like Spring Security's SecurityContextHolder: each request thread has its own flag,
 * and the finally block guarantees it never leaks into the next request served by the same pooled thread.
 */
@Component
public class TenantContext {

    private final ThreadLocal<Boolean> rootScope = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public <T> T runAsRoot(Supplier<T> work) {
        boolean previous = rootScope.get();
        rootScope.set(Boolean.TRUE);
        try {
            return work.get();
        } finally {
            rootScope.set(previous); // restores an outer scope correctly if calls are nested
        }
    }

    public void runAsRoot(Runnable work) {
        runAsRoot(() -> {
            work.run();
            return null;
        });
    }

    boolean isRootScope() {
        return rootScope.get();
    }
}
