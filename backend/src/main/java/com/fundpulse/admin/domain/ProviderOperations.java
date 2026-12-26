package com.fundpulse.admin.domain;

import com.fundpulse.admin.domain.AuditLog.Action;
import com.fundpulse.sourcing.api.ProviderRegistry;
import com.fundpulse.sourcing.api.ProviderRegistry.Change;
import com.fundpulse.sourcing.api.ProviderRegistry.Entry;
import com.fundpulse.sourcing.api.ProviderRegistry.Rights;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records what a data source allows. */
@Service
public class ProviderOperations {

    private final ProviderRegistry providers;
    private final AuditLog audit;

    ProviderOperations(ProviderRegistry providers, AuditLog audit) {
        this.providers = providers;
        this.audit = audit;
    }

    /** Needs a signed-in person, because the name of the reviewer is kept with the rights. */
    @Transactional
    public Entry recordRights(Actor actor, String code, Rights rights) {
        if (!actor.person()) {
            throw new AccessDeniedException("Only a person can review rights");
        }
        Change change = providers.recordRights(code, rights, actor.name());
        audit.done(actor, Action.RECORD_RIGHTS, code,
                Map.of("before", describe(change.before()), "after", describe(change.after())));
        return change.after();
    }

    private static Map<String, Object> describe(Entry entry) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("rights", new TreeSet<>(entry.provider().rights()));
        values.put("rightsEndOn", entry.provider().rightsEndOn());
        values.put("evidenceUrl", entry.evidenceUrl());
        return values;
    }
}
