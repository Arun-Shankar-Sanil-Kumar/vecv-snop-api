package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmProfile;
import com.vecv.snop.api.dto.AsmDtos.AssignedCluster;
import com.vecv.snop.api.dto.AsmDtos.ReportsTo;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.repository.DimensionMemberRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AsmProfileService {

    private final IdentityService identities;
    private final DimensionMemberRepository members;

    public AsmProfileService(IdentityService identities, DimensionMemberRepository members) {
        this.identities = identities;
        this.members = members;
    }

    @Transactional(readOnly = true)
    public AsmProfile currentProfile(Jwt jwt) {
        IdentityService.AsmScope scope = identities.asmScope(jwt);
        DimensionMember cluster = findMember(scope.clusterMemberId(), "assigned cluster");
        DimensionMember vertical = findMember(scope.verticalMemberId(), "assigned vertical");
        Optional<DimensionMember> rsm = findRsm(cluster);
        String region = rsm.flatMap(manager -> manager.getParent() == null
            ? Optional.empty() : members.findByMemberId(manager.getParent()))
            .map(DimensionMember::getName).orElse(null);
        String userId = jwt.getSubject();
        String displayName = jwt.getClaimAsString("name");
        if (displayName == null || displayName.isBlank()) {
            displayName = userId;
        }
        return new AsmProfile(userId, displayName, "ASM",
                new AssignedCluster(valueOr(cluster.getCode(), cluster.getMemberId()), cluster.getName()),
                List.of(valueOr(vertical.getCode(), vertical.getMemberId())),
                rsm.map(manager -> new ReportsTo(manager.getName(), "RSM", region)).orElse(null));
    }

    private Optional<DimensionMember> findRsm(DimensionMember cluster) {
        String parentId = cluster.getParent();
        for (int depth = 0; parentId != null && depth < 4; depth++) {
            DimensionMember parent = members.findByMemberId(parentId)
                    .orElseThrow(() -> ApiException.notFound("ERR_REPORTING_LINE_NOT_FOUND",
                            "The assigned cluster reporting hierarchy is incomplete."));
            if ("RSM".equals(parent.getLevel())) {
                return Optional.of(parent);
            }
            parentId = parent.getParent();
        }
        return Optional.empty();
    }

    private DimensionMember findMember(String memberId, String description) {
        return members.findByMemberId(memberId)
                .orElseThrow(() -> ApiException.notFound("ERR_ASM_SCOPE_MEMBER_NOT_FOUND",
                        "The " + description + " no longer exists."));
    }

    private static String valueOr(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}