package com.fundpulse.admin.web;

import com.fundpulse.admin.domain.Actor;
import com.fundpulse.admin.domain.ProviderOperations;
import com.fundpulse.ingestion.api.ProviderSettings;
import com.fundpulse.ingestion.api.ProviderSettings.Setting;
import com.fundpulse.sourcing.api.DataProvider;
import com.fundpulse.sourcing.api.ProviderRegistry;
import com.fundpulse.sourcing.api.ProviderRegistry.Entry;
import com.fundpulse.sourcing.api.ProviderRegistry.Rights;
import com.fundpulse.sourcing.api.UsageRight;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Data sources: which are in use, what they allow, and whether their settings are there. Never a setting's value. */
@Hidden
@RestController
@RequestMapping(AdminSecurityConfiguration.PATH + "/providers")
class ProviderController {

    private final ProviderRegistry registry;
    private final ProviderOperations operations;
    private final List<ProviderSettings> settings;

    ProviderController(ProviderRegistry registry, ProviderOperations operations, List<ProviderSettings> settings) {
        this.registry = registry;
        this.operations = operations;
        this.settings = settings;
    }

    @GetMapping
    ProviderList list() {
        List<Setting> all = settings.stream().flatMap(source -> source.settings().stream()).toList();
        return new ProviderList(registry.all().stream().map(entry -> Provider.of(entry, all)).toList());
    }

    @PutMapping("/{code}/rights")
    ProviderList recordRights(@AuthenticationPrincipal Actor actor, @PathVariable String code,
            @RequestBody @Valid RightsInput input) {
        String evidence = input.evidenceUrl() == null || input.evidenceUrl().isBlank() ? null : input.evidenceUrl();
        operations.recordRights(actor, code, new Rights(input.rights(), input.rightsEndOn(), evidence));
        return list();
    }

    record ProviderList(List<Provider> data) {
    }

    /** @param settings environment variables that it needs. Empty when it needs none */
    record Provider(String code, String name, boolean demo, boolean inUse, Long delayMinutes, Set<UsageRight> rights,
            LocalDate rightsEndOn, String evidenceUrl, String reviewer, LocalDate reviewedOn,
            List<Setting> settings) {

        private static Provider of(Entry entry, List<Setting> settings) {
            DataProvider provider = entry.provider();
            return new Provider(provider.code(), provider.name(), provider.synthetic(), entry.inUse(),
                    provider.declaredDelay() == null ? null : provider.declaredDelay().toMinutes(),
                    new TreeSet<>(provider.rights()), provider.rightsEndOn(), entry.evidenceUrl(), entry.reviewer(),
                    entry.reviewedOn(),
                    settings.stream().filter(setting -> setting.provider().equals(provider.code())).toList());
        }
    }

    /** Replaces everything that is recorded. Without a new address, the old evidence stays. */
    record RightsInput(@NotNull Set<@NotNull UsageRight> rights, LocalDate rightsEndOn,
            @Pattern(regexp = "|https://\\S{1,2000}", message = "must be an https address") String evidenceUrl) {
    }
}
