package com.vecv.snop.service;

import com.vecv.snop.api.dto.IdentityDtos.CurrentUser;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.repository.DimensionMemberRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdentityService {

    public static final String CLAIM_DEALER = "dealer_member_id";
    public static final String CLAIM_ASM_CLUSTER = "asm_cluster_member_id";
    public static final String CLAIM_ASM_VERTICAL = "asm_vertical_member_id";

    private final DimensionMemberRepository dimensionMembers;

    public IdentityService(DimensionMemberRepository dimensionMembers) {

        this.dimensionMembers = dimensionMembers;
    }

    @Transactional(readOnly = true)
    public CurrentUser currentUser(Jwt jwt) {
        String dealerMemberId = stringClaim(jwt, CLAIM_DEALER);
        String dealerCode = null;
        String dealerName = null;
        if (dealerMemberId != null) {
            Optional<DimensionMember> dealer = dimensionMembers.findByMemberId(dealerMemberId);
            dealerCode = dealer.map(DimensionMember::getSourceCode).orElse(null);
            dealerName = dealer.map(DimensionMember::getName).orElse(null);
            if (dealerCode == null) {
                dealerCode = dealer.map(DimensionMember::getCode).orElse(null);
            }
        }
        return new CurrentUser(
                jwt.getSubject(),
                stringClaim(jwt, "name"),
                dealerMemberId,
                dealerCode,
                dealerName,
                roles(jwt));
    }

    public void authorize(Jwt jwt, String dealerId) {
        String claim = stringClaim(jwt, CLAIM_DEALER);
        if (claim != null && claim.equals(dealerId)) {
            return;
        }
        if (claim == null && roles(jwt).stream().anyMatch(role -> role.equals("SNOP_ADMIN") || role.equals("ADMIN"))) {
            return;
        }
        throw ApiException.forbidden("ERR_DEALER_SCOPE",
                "The token is bound to dealer " + claim + " and cannot act on dealer " + dealerId + ".");
    }

    public String dealerIdOf(Jwt jwt) {
        return stringClaim(jwt, CLAIM_DEALER);
    }

    @Transactional(readOnly = true)
    public AsmScope asmScope(Jwt jwt) {
        if (roles(jwt).stream().noneMatch(role -> role.equals("CSM") || role.equals("ASM"))) {
            throw ApiException.forbidden("ERR_ASM_SCOPE", "The token is not authorized for ASM/CSM operations.");
        }
        String clusterId = stringClaim(jwt, CLAIM_ASM_CLUSTER);
        String verticalId = stringClaim(jwt, CLAIM_ASM_VERTICAL);
        if (clusterId == null || verticalId == null
                || !isActiveMember(clusterId, "CLUSTER")
                || !isActiveMember(verticalId, "VERTICAL")) {
            throw ApiException.forbidden("ERR_ASM_SCOPE",
                    "The token must contain one active cluster and one active product vertical.");
        }
        return new AsmScope(clusterId, verticalId);
    }

    private boolean isActiveMember(String memberId, String level) {
        return dimensionMembers.findByMemberId(memberId)
                .filter(member -> level.equals(member.getLevel()))
                .filter(member -> !Boolean.FALSE.equals(member.getIsActive()))
                .isPresent();
    }

    private static List<String> roles(Jwt jwt) {
        Object claim = jwt.getClaim("roles");
        if (claim instanceof java.util.Collection<?> values) {
            List<String> roles = new ArrayList<>();
            for (Object value : values) {
                roles.add(String.valueOf(value));
            }
            return List.copyOf(roles);
        }
        if (claim == null) {
            return List.of();
        }
        return List.of(String.valueOf(claim));
    }

    private static String stringClaim(Jwt jwt, String claim) {
        Object value = jwt.getClaim(claim);
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return text.isBlank() || "null".equals(text) ? null : text;
    }

    public record AsmScope(String clusterMemberId, String verticalMemberId) {
    }
}
