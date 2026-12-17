package com.talentOS.talentos.common.persistence;

import java.util.Set;

import org.springframework.data.domain.Sort;

import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ErrorCode;

/**
 * Only explicitly listed fields may be used in {@code ?sort=}. Without this, a client could sort by any entity
 * attribute, including ones not in the response (e.g. password_hash, letting it infer hashes by ordering), and an
 * unknown name would surface as a 500 from deep inside Spring Data instead of a clear 400.
 */
public final class SortWhitelist {

    private SortWhitelist() {
    }

    public static void require(Sort sort, Set<String> allowed) {
        for (Sort.Order order : sort) {
            if (!allowed.contains(order.getProperty())) {
                throw new ApiException(ErrorCode.INVALID_PARAMETER,
                        "Cannot sort by '%s'. Allowed: %s".formatted(order.getProperty(),
                                String.join(", ", allowed.stream().sorted().toList())));
            }
        }
    }
}
