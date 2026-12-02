package com.vecv.snop.service;

import com.vecv.snop.api.dto.LoginDtos.LoginRequest;
import com.vecv.snop.api.dto.LoginDtos.LoginResponse;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.config.JwtSecretKey;
import com.vecv.snop.domain.AppUser;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.domain.AppRole;
import com.vecv.snop.domain.UserRole;
import com.vecv.snop.repository.AppUserRepository;
import com.vecv.snop.repository.DimensionMemberRepository;
import com.vecv.snop.repository.UserScopeRepository;
import com.vecv.snop.repository.AppRoleRepository;
import com.vecv.snop.repository.UserRoleRepository;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TokenService {

    private static final String DEALER_LEVEL = "DEALER";
    private static final String CLUSTER_LEVEL = "CLUSTER";
    private static final String VERTICAL_LEVEL = "VERTICAL";
    private static final String DEFAULT_ROLE = "DEALER";

    private final AppUserRepository appUsers;
    private final UserRoleRepository userRoles;
    private final AppRoleRepository roleCatalog;
    private final UserScopeRepository userScopes;
    private final DimensionMemberRepository dimensionMembers;
    private final PasswordEncoder passwordEncoder;
    private final byte[] secretKey;
    private final Duration ttl;

    public TokenService(AppUserRepository appUsers,
                        UserRoleRepository userRoles,
                        AppRoleRepository roleCatalog,
                        UserScopeRepository userScopes,
                        DimensionMemberRepository dimensionMembers,
                        PasswordEncoder passwordEncoder,
                        @Value("${app.auth.jwt-secret}") String jwtSecret,
                        @Value("${app.auth.token-ttl-minutes:10}") long ttlMinutes) {
        if (ttlMinutes <= 0) {
            throw new IllegalStateException("app.auth.token-ttl-minutes must be greater than 0");
        }
        this.appUsers = appUsers;
        this.userRoles = userRoles;
        this.roleCatalog = roleCatalog;
        this.userScopes = userScopes;
        this.dimensionMembers = dimensionMembers;
        this.passwordEncoder = passwordEncoder;
        this.secretKey = JwtSecretKey.decode(jwtSecret);
        this.ttl = Duration.ofMinutes(ttlMinutes);
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        AppUser user = appUsers.findByUserId(request.username()).orElse(null);
        if (user == null
                || !Boolean.TRUE.equals(user.getIsActive())
                || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("ERR_INVALID_CREDENTIALS",
                    "The username or password is incorrect.");
        }
        List<String> roleCodes = roleCodes(user.getUserId());
        String dealerId = dealerClaim(user.getAnchorMember());
        AsmClaims asmClaims = asmClaims(user, roleCodes);
        Instant issuedAt = Instant.now();
        Instant expiresAt = issuedAt.plus(ttl);
        String token = sign(user, roleCodes, dealerId, asmClaims, issuedAt, expiresAt);
        return new LoginResponse(token, "Bearer", expiresAt, user.getUserId(), user.getDisplayName(), roleCodes);
    }

    private List<String> roleCodes(String userId) {
        List<String> codes = new ArrayList<>();
        for (UserRole userRole : userRoles.findByAppUser(userId)) {
            roleCatalog.findByRoleId(userRole.getAppRole())
                    .map(AppRole::getCode)
                    .ifPresent(codes::add);
        }
        if (codes.isEmpty()) {
            codes.add(DEFAULT_ROLE);
        }
        return List.copyOf(codes);
    }

    private String dealerClaim(String anchorMember) {
        if (anchorMember == null || anchorMember.isBlank()) {
            return null;
        }
        return dimensionMembers.findByMemberId(anchorMember.trim())
                .filter(member -> DEALER_LEVEL.equals(member.getLevel()))
                .map(DimensionMember::getMemberId)
                .orElse(null);
    }

    private AsmClaims asmClaims(AppUser user, List<String> roleCodes) {
        if (roleCodes.stream().noneMatch(role -> role.equals("CSM") || role.equals("ASM"))) {
            return null;
        }
        DimensionMember cluster = user.getAnchorMember() == null ? null
                : dimensionMembers.findByMemberId(user.getAnchorMember().trim())
                        .filter(member -> CLUSTER_LEVEL.equals(member.getLevel()))
                        .filter(member -> !Boolean.FALSE.equals(member.getIsActive()))
                        .orElse(null);
        List<String> verticalScopes = userScopes.findActiveProductVerticals(user.getUserId());
        DimensionMember vertical = verticalScopes.size() != 1 ? null
            : dimensionMembers.findByMemberId(verticalScopes.getFirst())
                        .filter(member -> VERTICAL_LEVEL.equals(member.getLevel()))
                        .filter(member -> !Boolean.FALSE.equals(member.getIsActive()))
                        .filter(member -> "LMD".equals(member.getCode()) || "HD".equals(member.getCode()))
                        .orElse(null);
        if (cluster == null || vertical == null) {
            throw ApiException.serverFault("ERR_CSM_SCOPE_CONFIGURATION",
                    "The CSM account must have one active cluster anchor and one active LMD or HD assignment.");
        }
        return new AsmClaims(cluster.getMemberId(), vertical.getMemberId());
    }

    private String sign(AppUser user, List<String> roleCodes, String dealerId, AsmClaims asmClaims,
                        Instant issuedAt, Instant expiresAt) {
        try {
            JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
                    .subject(user.getUserId())
                    .claim("name", user.getDisplayName())
                    .claim("roles", roleCodes)
                    .issueTime(Date.from(issuedAt))
                    .expirationTime(Date.from(expiresAt));
            if (dealerId != null) {
                claims.claim(IdentityService.CLAIM_DEALER, dealerId);
            }
            if (asmClaims != null) {
                claims.claim(IdentityService.CLAIM_ASM_CLUSTER, asmClaims.clusterMemberId());
                claims.claim(IdentityService.CLAIM_ASM_VERTICAL, asmClaims.verticalMemberId());
            }
            SignedJWT jwt = new SignedJWT(
                    new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build(),
                    claims.build());
            jwt.sign(new MACSigner(secretKey));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw ApiException.serverFault("ERR_TOKEN_SIGNING", "Could not sign the authentication token.");
        }
    }

    private record AsmClaims(String clusterMemberId, String verticalMemberId) {
    }
}
