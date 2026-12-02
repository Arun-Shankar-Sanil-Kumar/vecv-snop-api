package com.vecv.snop.api;

import com.vecv.snop.api.dto.SubmissionDtos.SubmitPreview;
import com.vecv.snop.api.dto.SubmissionDtos.SubmitRequest;
import com.vecv.snop.api.dto.SubmissionDtos.SubmitResult;
import com.vecv.snop.service.IdentityService;
import com.vecv.snop.service.SubmissionService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dealers/{dealerId}/cycles/{cycleId}")
public class SubmissionController {

    private final IdentityService identities;
    private final SubmissionService submissions;

    public SubmissionController(IdentityService identities, SubmissionService submissions) {
        this.identities = identities;
        this.submissions = submissions;
    }

    @GetMapping("/submit-preview")
    public SubmitPreview getDealerSubmitPreview(@AuthenticationPrincipal Jwt jwt,
                                                @PathVariable String dealerId,
                                                @PathVariable String cycleId) {
        identities.authorize(jwt, dealerId);
        return submissions.preview(dealerId, cycleId);
    }

    @PostMapping("/submit")
    public SubmitResult submitDealerIndent(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable String dealerId,
                                           @PathVariable String cycleId,
                                           @RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @Valid @RequestBody SubmitRequest request) {
        identities.authorize(jwt, dealerId);
        return submissions.submit(dealerId, cycleId, request, idempotencyKey);
    }
}
