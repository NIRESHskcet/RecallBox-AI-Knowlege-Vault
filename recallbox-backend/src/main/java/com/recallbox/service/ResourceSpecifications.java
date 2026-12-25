package com.recallbox.service;

import com.recallbox.entity.Favorite;
import com.recallbox.entity.ProcessingStatus;
import com.recallbox.entity.Resource;
import com.recallbox.entity.ResourceType;
import com.recallbox.entity.Tag;
import com.recallbox.entity.UserCollection;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Every query is scoped to the owning user and excludes soft-deleted rows. */
public final class ResourceSpecifications {

    public record Filter(String q, ResourceType type, ProcessingStatus status, UUID collectionId, Boolean favorite, String tag) { }

    private ResourceSpecifications() { }

    public static Specification<Resource> forUser(UUID userId, Filter f) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            ps.add(cb.equal(root.get("userId"), userId));
            ps.add(cb.isNull(root.get("deletedAt")));
            if (f.type() != null) ps.add(cb.equal(root.get("resourceType"), f.type()));
            if (f.status() != null) ps.add(cb.equal(root.get("processingStatus"), f.status()));
            if (f.collectionId() != null) {
                Join<Resource, UserCollection> j = root.join("collections", JoinType.INNER);
                ps.add(cb.equal(j.get("id"), f.collectionId()));
            }
            if (f.tag() != null && !f.tag().isBlank()) {
                Join<Resource, Tag> t = root.join("tags", JoinType.INNER);
                ps.add(cb.equal(t.<String>get("normalizedName"), TagNames.normalize(f.tag())));
            }
            if (f.favorite() != null) {
                Subquery<UUID> sq = query.subquery(UUID.class);
                Root<Favorite> fav = sq.from(Favorite.class);
                sq.select(fav.get("id").<UUID>get("resourceId")).where(
                        cb.equal(fav.get("id").<UUID>get("resourceId"), root.get("id")),
                        cb.equal(fav.get("id").<UUID>get("userId"), userId));
                ps.add(f.favorite() ? cb.exists(sq) : cb.not(cb.exists(sq)));
            }
            if (f.q() != null && !f.q().isBlank()) {
                String like = "%" + escapeLike(f.q().trim().toLowerCase(Locale.ROOT)) + "%";
                Subquery<UUID> tagMatch = query.subquery(UUID.class);
                Root<Resource> sr = tagMatch.from(Resource.class);
                Join<Resource, Tag> st = sr.join("tags", JoinType.INNER);
                tagMatch.select(sr.<UUID>get("id")).where(cb.equal(sr.get("id"), root.get("id")), cb.like(cb.lower(st.<String>get("name")), like, '\\'));
                ps.add(cb.or(
                        cb.like(cb.lower(root.<String>get("title")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("description")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("url")), like, '\\'),
                        cb.like(cb.lower(root.<String>get("sourceDomain")), like, '\\'),
                        cb.exists(tagMatch)));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
