package com.fundpulse.fund.persistence;

import com.fundpulse.fund.domain.FundSearch;
import com.fundpulse.fund.domain.FundSearch.Direction;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.springframework.data.jpa.domain.Specification;

/** Turns a search into query conditions. */
public final class SchemeFilters {

    private static final char ESCAPE = '\\';

    private SchemeFilters() {
    }

    /** Every fact shown in a row must come from a source that may be shown. At least one plan must be, too. */
    public static Specification<Scheme> visible(Collection<String> providers) {
        return (scheme, query, cb) -> cb.and(
                scheme.get("providerCode").in(providers),
                scheme.get("amc").get("providerCode").in(providers),
                cb.or(scheme.get("category").isNull(),
                        scheme.join("category", JoinType.LEFT).get("providerCode").in(providers)),
                hasPlan(scheme, query, cb, plan -> plan.get("providerCode").in(providers)));
    }

    /** Schemes with a visible plan that has one of the codes. */
    public static Specification<Scheme> hasCode(Collection<String> schemeCodes, Collection<String> providers) {
        return visible(providers).and((scheme, query, cb) -> hasPlan(scheme, query, cb, plan -> cb.and(
                plan.get("providerCode").in(providers), plan.get("schemeCode").in(schemeCodes))));
    }

    public static Specification<Scheme> inCategories(Collection<String> categoryCodes, Collection<String> providers) {
        return visible(providers).and((scheme, query, cb) ->
                scheme.get("category").get("code").in(categoryCodes));
    }

    public static Specification<Scheme> matching(FundSearch search, Collection<String> providers) {
        return visible(providers).and((scheme, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (!search.amcs().isEmpty()) {
                all.add(scheme.get("amc").get("code").in(search.amcs()));
            }
            if (!search.categories().isEmpty()) {
                all.add(scheme.get("category").get("code").in(search.categories()));
            }
            if (search.status() != null) {
                all.add(cb.equal(scheme.get("status"), search.status()));
            }
            // One and the same plan must fit the plan, the option and a code, not three different ones.
            all.add(hasPlan(scheme, query, cb, plan -> {
                List<Predicate> fits = new ArrayList<>();
                fits.add(plan.get("providerCode").in(providers));
                if (search.plan() != null) {
                    fits.add(cb.equal(plan.get("planType"), search.plan()));
                }
                if (search.option() != null) {
                    fits.add(cb.equal(plan.get("optionType"), search.option()));
                }
                if (search.text() != null) {
                    fits.add(cb.or(namesContain(scheme, cb, search.text()), isIdentifiedBy(plan, cb, search.text())));
                }
                return cb.and(fits.toArray(Predicate[]::new));
            }));
            if (query.getResultType() == Scheme.class) {
                query.orderBy(order(scheme, cb, search));
            }
            return cb.and(all.toArray(Predicate[]::new));
        });
    }

    private static Predicate hasPlan(
            Root<Scheme> scheme, CriteriaQuery<?> query, CriteriaBuilder cb, Function<Root<SchemePlan>, Predicate> fits) {
        Subquery<Integer> plans = query.subquery(Integer.class);
        Root<SchemePlan> plan = plans.from(SchemePlan.class);
        return cb.exists(plans.select(cb.literal(1))
                .where(cb.equal(plan.get("scheme"), scheme), fits.apply(plan)));
    }

    private static Predicate isIdentifiedBy(Root<SchemePlan> plan, CriteriaBuilder cb, String text) {
        String code = text.toUpperCase(Locale.ROOT);
        return cb.or(
                cb.equal(plan.get("schemeCode"), code),
                cb.equal(plan.get("isin"), code),
                cb.equal(plan.get("isinReinvestment"), code));
    }

    private static Predicate namesContain(Root<Scheme> scheme, CriteriaBuilder cb, String text) {
        Path<String> name = scheme.get("name");
        Path<String> amc = scheme.get("amc").get("name");
        return cb.and(Arrays.stream(text.toLowerCase(Locale.ROOT).split("\\s+"))
                .filter(word -> !word.isEmpty())
                .map(word -> "%" + word.replaceAll("[\\\\%_]", "\\\\$0") + "%")
                .map(pattern -> cb.or(
                        cb.like(cb.lower(name), pattern, ESCAPE), cb.like(cb.lower(amc), pattern, ESCAPE)))
                .toArray(Predicate[]::new));
    }

    /** Missing values are last in both directions. The name and ID keep pages stable. */
    private static List<Order> order(Root<Scheme> scheme, CriteriaBuilder cb, FundSearch search) {
        Expression<String> name = cb.lower(scheme.get("name"));
        List<Order> order = new ArrayList<>();
        switch (search.sort()) {
            case NAME -> order.add(directed(cb, name, search.direction()));
            case AMC -> order.add(directed(cb, cb.lower(scheme.get("amc").get("name")), search.direction()));
            case CATEGORY -> {
                Path<String> category = scheme.join("category", JoinType.LEFT).get("name");
                order.add(cb.asc(cb.selectCase().when(category.isNull(), 1).otherwise(0)));
                order.add(directed(cb, cb.lower(category), search.direction()));
            }
        }
        if (search.sort() != FundSearch.Sort.NAME) {
            order.add(cb.asc(name));
        }
        order.add(cb.asc(scheme.get("id")));
        return order;
    }

    private static Order directed(CriteriaBuilder cb, Expression<String> value, Direction direction) {
        return direction == Direction.ASC ? cb.asc(value) : cb.desc(value);
    }
}
