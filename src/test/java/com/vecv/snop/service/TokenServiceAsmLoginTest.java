package com.vecv.snop.service;

import com.nimbusds.jwt.SignedJWT;
import com.vecv.snop.api.dto.LoginDtos.LoginRequest;
import com.vecv.snop.api.dto.LoginDtos.LoginResponse;
import com.vecv.snop.domain.AppRole;
import com.vecv.snop.domain.AppUser;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.UserRole;
import com.vecv.snop.repository.AppRoleRepository;
import com.vecv.snop.repository.AppUserRepository;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.UserScopeRepository;
import com.vecv.snop.repository.UserRoleRepository;
import java.text.ParseException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TokenServiceAsmLoginTest {

    private static final String SECRET = "dmVjdi1zbm9wLWRlbW8tc2lnbmluZy1rZXktMzItYnl0ZXMhIQ==";

    @Test
    void csmLoginMintsClusterAndSingleVerticalClaimsWithoutDealerClaim() throws ParseException {
        AppUser user = user("U-C-CSMN", "D-CSM-N");
        UserRole userRole = role("R-CSM");
        AppRole role = roleDefinition("R-CSM", "CSM");
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", "CSM-N");
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", "HD");
        TokenService tokens = tokens(user, userRole, role, cluster, List.of(vertical.getMemberId()),
            mock(DimensionMemberRepository.class));

        LoginResponse response = tokens.login(new LoginRequest(user.getUserId(), "password"));
        var claims = SignedJWT.parse(response.token()).getJWTClaimsSet();

        assertThat(claims.getStringClaim(IdentityService.CLAIM_ASM_CLUSTER)).isEqualTo("D-CSM-N");
        assertThat(claims.getStringClaim(IdentityService.CLAIM_ASM_VERTICAL)).isEqualTo("P-VERT-HD");
        assertThat(claims.getClaim(IdentityService.CLAIM_DEALER)).isNull();
    }

        @Test
        void csmLoginRejectsMissingOrMultipleActiveVerticalScopes() {
        AppUser user = user("U-C-CSMN", "D-CSM-N");
        UserRole userRole = role("R-CSM");
        AppRole role = roleDefinition("R-CSM", "CSM");
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", "CSM-N");

        assertThatThrownBy(() -> tokens(user, userRole, role, cluster, List.of(), mock(DimensionMemberRepository.class))
            .login(new LoginRequest(user.getUserId(), "password")))
            .isInstanceOf(com.vecv.snop.api.error.ApiException.class);
        assertThatThrownBy(() -> tokens(user, userRole, role, cluster,
            List.of("P-VERT-HD", "P-VERT-LMD"), mock(DimensionMemberRepository.class))
            .login(new LoginRequest(user.getUserId(), "password")))
            .isInstanceOf(com.vecv.snop.api.error.ApiException.class);
        }

    @Test
    void dealerLoginKeepsTheExistingDealerClaimAndDoesNotNeedAsmAssignment() throws ParseException {
        AppUser user = user("U-D-1", "D-DLR-1");
        UserRole userRole = role("R-DLR");
        AppRole role = roleDefinition("R-DLR", "DEALER");
        DimensionMember dealer = member("D-DLR-1", "DEALER", "DLR-1");
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        when(members.findByMemberId("D-DLR-1")).thenReturn(Optional.of(dealer));

        TokenService tokens = tokens(user, userRole, role, null, List.of(), members);

        LoginResponse response = tokens.login(new LoginRequest(user.getUserId(), "password"));
        var claims = SignedJWT.parse(response.token()).getJWTClaimsSet();

        assertThat(claims.getStringClaim(IdentityService.CLAIM_DEALER)).isEqualTo("D-DLR-1");
        assertThat(claims.getClaim(IdentityService.CLAIM_ASM_CLUSTER)).isNull();
        assertThat(claims.getClaim(IdentityService.CLAIM_ASM_VERTICAL)).isNull();
    }

    private static TokenService tokens(AppUser user, UserRole userRole, AppRole role,
                                       DimensionMember cluster, List<String> verticalScopes,
                                       DimensionMemberRepository members) {
        AppUserRepository users = mock(AppUserRepository.class);
        UserRoleRepository userRoles = mock(UserRoleRepository.class);
        AppRoleRepository roleCatalog = mock(AppRoleRepository.class);
        UserScopeRepository scopes = mock(UserScopeRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        when(users.findByUserId(user.getUserId())).thenReturn(Optional.of(user));
        when(userRoles.findByAppUser(user.getUserId())).thenReturn(List.of(userRole));
        when(roleCatalog.findByRoleId(userRole.getAppRole())).thenReturn(Optional.of(role));
        when(scopes.findActiveProductVerticals(user.getUserId())).thenReturn(verticalScopes);
        when(passwords.matches("password", "hash")).thenReturn(true);
        if (!verticalScopes.isEmpty()) {
            when(members.findByMemberId(cluster.getMemberId())).thenReturn(Optional.of(cluster));
            for (String verticalId : verticalScopes) {
                when(members.findByMemberId(verticalId))
                        .thenReturn(Optional.of(member(verticalId, "VERTICAL", verticalId.endsWith("HD") ? "HD" : "LMD")));
            }
        }
        return new TokenService(users, userRoles, roleCatalog, scopes, members, passwords, SECRET, 10);
    }

    private static AppUser user(String userId, String anchor) {
        AppUser user = new AppUser();
        user.setUserId(userId);
        user.setDisplayName(userId);
        user.setAnchorMember(anchor);
        user.setIsActive(true);
        user.setPasswordHash("hash");
        return user;
    }

    private static UserRole role(String roleId) {
        UserRole role = new UserRole();
        role.setAppRole(roleId);
        return role;
    }

    private static AppRole roleDefinition(String roleId, String code) {
        AppRole role = new AppRole();
        role.setRoleId(roleId);
        role.setCode(code);
        return role;
    }

    private static DimensionMember member(String memberId, String level, String code) {
        DimensionMember member = new DimensionMember();
        member.setMemberId(memberId);
        member.setLevel(level);
        member.setCode(code);
        member.setIsActive(true);
        return member;
    }
}
