package com.vecv.snop.service;

import com.vecv.snop.api.dto.AsmDtos.AsmProfile;
import com.vecv.snop.domain.DimensionMember;
import com.vecv.snop.repository.DimensionMemberRepository;
import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AsmProfileServiceTest {

    @Test
    void profileUsesTheTokenAssignmentAndExistingParentHierarchy() {
        IdentityService identities = mock(IdentityService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", "NORTH", "North Cluster", "D-RSM-N");
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", "HD", "Heavy Duty", null);
        DimensionMember rsm = member("D-RSM-N", "RSM", "RSM-N", "RSM North", "D-REG-N");
        DimensionMember region = member("D-REG-N", "REGION", "REG-N", "North Region", null);
        when(identities.asmScope(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new IdentityService.AsmScope("D-CSM-N", "P-VERT-HD"));
        when(members.findByMemberId("D-CSM-N")).thenReturn(Optional.of(cluster));
        when(members.findByMemberId("P-VERT-HD")).thenReturn(Optional.of(vertical));
        when(members.findByMemberId("D-RSM-N")).thenReturn(Optional.of(rsm));
        when(members.findByMemberId("D-REG-N")).thenReturn(Optional.of(region));

        AsmProfileService service = new AsmProfileService(identities, members);
        AsmProfile profile = service.currentProfile(Jwt.withTokenValue("token").header("alg", "none")
                .subject("U-CSMN").claim("name", "North ASM").claim("roles", java.util.List.of("CSM")).build());

        assertThat(profile.userId()).isEqualTo("U-CSMN");
        assertThat(profile.cluster().id()).isEqualTo("NORTH");
        assertThat(profile.verticals()).containsExactly("HD");
        assertThat(profile.reportsTo().name()).isEqualTo("RSM North");
        assertThat(profile.reportsTo().region()).isEqualTo("North Region");
    }

    @Test
    void profileIsAvailableWhenNoRsmIsConfigured() {
        IdentityService identities = mock(IdentityService.class);
        DimensionMemberRepository members = mock(DimensionMemberRepository.class);
        DimensionMember cluster = member("D-CSM-N", "CLUSTER", "NORTH", "North Cluster", null);
        DimensionMember vertical = member("P-VERT-HD", "VERTICAL", "HD", "Heavy Duty", null);
        when(identities.asmScope(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new IdentityService.AsmScope("D-CSM-N", "P-VERT-HD"));
        when(members.findByMemberId("D-CSM-N")).thenReturn(Optional.of(cluster));
        when(members.findByMemberId("P-VERT-HD")).thenReturn(Optional.of(vertical));

        AsmProfile profile = new AsmProfileService(identities, members).currentProfile(
                Jwt.withTokenValue("token").header("alg", "none").subject("U-CSMN").build());

        assertThat(profile.cluster().name()).isEqualTo("North Cluster");
        assertThat(profile.verticals()).containsExactly("HD");
        assertThat(profile.reportsTo()).isNull();
    }

        @Test
        void profileControllerReturnsTheResolvedProfile() {
        AsmProfile profile = new AsmProfile("U-CSMN", "North ASM", "ASM",
            new com.vecv.snop.api.dto.AsmDtos.AssignedCluster("NORTH", "North Cluster"),
            List.of("HD"), null);
        AsmProfileService profiles = mock(AsmProfileService.class);
        when(profiles.currentProfile(org.mockito.ArgumentMatchers.any())).thenReturn(profile);

        assertThat(new com.vecv.snop.api.AsmProfileController(profiles)
            .currentProfile(Jwt.withTokenValue("token").header("alg", "none").subject("U-CSMN").build()))
            .isSameAs(profile);
        }

        private static DimensionMember member(String id, String level, String code, String name, String parent) {
        DimensionMember member = new DimensionMember();
        member.setMemberId(id);
        member.setLevel(level);
        member.setCode(code);
        member.setName(name);
        member.setParent(parent);
        member.setIsActive(true);
        return member;
    }
}
