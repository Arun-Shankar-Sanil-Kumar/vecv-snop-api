package com.vecv.snop.service;

import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.repository.DimensionMemberRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IdentityServiceAsmScopeTest {

    @Test
    void csmScopeRequiresCsmRoleAndValidatedClusterAndVerticalClaims() {
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        when(members.findByMemberId("D-CSM-N")).thenReturn(Optional.of(member("D-CSM-N", "CLUSTER")));
        when(members.findByMemberId("P-VERT-HD")).thenReturn(Optional.of(member("P-VERT-HD", "VERTICAL")));
        IdentityService identities = new IdentityService(members);

        IdentityService.AsmScope scope = identities.asmScope(csmToken("D-CSM-N", "P-VERT-HD"));

        assertThat(scope.clusterMemberId()).isEqualTo("D-CSM-N");
        assertThat(scope.verticalMemberId()).isEqualTo("P-VERT-HD");
    }

    @Test
    void csmTokenCannotUseDealerAuthorizationAndMissingVerticalIsRejected() {
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        when(members.findByMemberId("D-CSM-N")).thenReturn(Optional.of(member("D-CSM-N", "CLUSTER")));
        IdentityService identities = new IdentityService(members);
        Jwt token = csmToken("D-CSM-N", null);

        assertThatThrownBy(() -> identities.authorize(token, "D-DLR-SHARMA"))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getErrorCode())
                .isEqualTo("ERR_DEALER_SCOPE");
        assertThatThrownBy(() -> identities.asmScope(token))
                .isInstanceOf(ApiException.class)
                .extracting(exception -> ((ApiException) exception).getErrorCode())
                .isEqualTo("ERR_ASM_SCOPE");
    }

    private static Jwt csmToken(String clusterId, String verticalId) {
        Jwt.Builder builder = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .claim("sub", "U-C-CSMN")
                .claim("roles", java.util.List.of("CSM"))
                .claim(IdentityService.CLAIM_ASM_CLUSTER, clusterId);
        if (verticalId != null) {
            builder.claim(IdentityService.CLAIM_ASM_VERTICAL, verticalId);
        }
        return builder.build();
    }

    private static DimensionMember member(String memberId, String level) {
        DimensionMember member = new DimensionMember();
        member.setMemberId(memberId);
        member.setLevel(level);
        member.setIsActive(true);
        return member;
    }
}
