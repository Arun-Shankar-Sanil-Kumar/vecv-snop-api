package com.vecv.snop.api;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import com.vecv.snop.api.dto.AsmDtos.LineFilters;
import com.vecv.snop.api.dto.AsmDtos.LinesResponse;
import com.vecv.snop.api.dto.AsmDtos.OverrideRequest;
import com.vecv.snop.api.dto.AsmDtos.SubmissionResponse;
import com.vecv.snop.api.dto.AsmDtos.SummaryResponse;
import com.vecv.snop.api.dto.AsmDtos.VerticalRequest;
import com.vecv.snop.api.error.ApiException;
import com.vecv.snop.api.error.StaleAsmWriteException;
import com.vecv.snop.service.AsmCycleContext;
import com.vecv.snop.service.AsmModerationService;
import com.vecv.snop.service.CsmCycleContextService;
import com.vecv.snop.service.CsmSubmissionService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PostMapping;

@RestController
@RequestMapping("/asm/cycles/{cycleId}")
public class AsmModerationController {

    private static final int MAX_PAGE_SIZE = 500;

    private final CsmCycleContextService contexts;
    private final AsmModerationService moderation;
    private final CsmSubmissionService submissions;

    public AsmModerationController(CsmCycleContextService contexts,
                                   AsmModerationService moderation,
                                   CsmSubmissionService submissions) {
        this.contexts = contexts;
        this.moderation = moderation;
        this.submissions = submissions;
    }

    @GetMapping("/lines")
    public LinesResponse listLines(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable String cycleId,
                                   @RequestParam String vertical,
                                   @RequestParam(required = false) String q,
                                @RequestParam(required = false) List<String> subVertical,
                                @RequestParam(required = false) List<String> fert,
                                   @RequestParam(required = false) List<String> segment,
                                   @RequestParam(required = false) List<String> mpg,
                                   @RequestParam(required = false) List<String> tonnage,
                                   @RequestParam(required = false) List<String> fuel,
                                   @RequestParam(required = false) List<String> cabin,
                                   @RequestParam(required = false) List<String> status,
                                   @RequestParam(required = false) List<String> dealer,
                                   @RequestParam(required = false) String dealerMatch,
                                   @RequestParam(defaultValue = "1") int page,
                                   @RequestParam(defaultValue = "50") int pageSize) {
        requireAssignedVertical(contexts.resolve(jwt, cycleId), vertical);
        if (page < 1 || pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("ERR_PAGINATION_INVALID", "Page must be positive and pageSize must be between 1 and 500.");
        }
                    return moderation.listLines(jwt, cycleId, q,
                        new LineFilters(subVertical, fert, segment, mpg, tonnage, fuel, cabin, status, dealer, dealerMatch),
                        page, pageSize);
    }

    @GetMapping("/lines/{fertCode}")
    public ResponseEntity<AsmLine> getLine(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable String cycleId,
                                           @PathVariable String fertCode) {
        AsmLine line = findLine(jwt, cycleId, fertCode);
        return ResponseEntity.ok().eTag(etag(line)).body(line);
    }

    @PutMapping("/lines/{fertCode}/override")
    public ResponseEntity<AsmLine> putOverride(@AuthenticationPrincipal Jwt jwt,
                                               @PathVariable String cycleId,
                                               @PathVariable String fertCode,
                                               @RequestHeader(value = "If-Match", required = false) String ifMatch,
                                               @RequestBody(required = false) OverrideRequest request) {
        if (request == null) {
            throw ApiException.badRequest("ERR_BODY_REQUIRED", "An override request body is required.");
        }
        AsmLine line;
        try {
            line = moderation.updateOverride(jwt, cycleId, fertCode, ifMatch, request);
        } catch (StaleAsmWriteException exception) {
            AsmLine current = exception.getCurrentLine();
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED).eTag(etag(current)).body(current);
        } catch (ObjectOptimisticLockingFailureException exception) {
            return latestLineAfterPersistenceConflict(jwt, cycleId, fertCode, ifMatch, exception);
        }
        return ResponseEntity.ok().eTag(etag(line)).body(line);
    }

    @DeleteMapping("/lines/{fertCode}/override")
    public ResponseEntity<AsmLine> clearOverride(@AuthenticationPrincipal Jwt jwt,
                                                 @PathVariable String cycleId,
                                                 @PathVariable String fertCode,
                                                 @RequestHeader(value = "If-Match", required = false) String ifMatch) {
        AsmLine line;
        try {
            line = moderation.clearOverride(jwt, cycleId, fertCode, ifMatch);
        } catch (StaleAsmWriteException exception) {
            AsmLine current = exception.getCurrentLine();
            return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED).eTag(etag(current)).body(current);
        } catch (ObjectOptimisticLockingFailureException exception) {
            return latestLineAfterPersistenceConflict(jwt, cycleId, fertCode, ifMatch, exception);
        }
        return ResponseEntity.ok().eTag(etag(line)).body(line);
    }

    @GetMapping("/summary")
    public SummaryResponse summary(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable String cycleId) {
        return submissions.summary(jwt, cycleId);
    }

    @PostMapping("/submit")
    public SubmissionResponse submit(@AuthenticationPrincipal Jwt jwt,
                                     @PathVariable String cycleId,
                                     @RequestBody(required = false) VerticalRequest request) {
        requireVerticalBody(jwt, cycleId, request);
        return submissions.submit(jwt, cycleId);
    }

    @PostMapping("/reopen")
    public SubmissionResponse reopen(@AuthenticationPrincipal Jwt jwt,
                                     @PathVariable String cycleId,
                                     @RequestBody(required = false) VerticalRequest request) {
        requireVerticalBody(jwt, cycleId, request);
        return submissions.reopen(jwt, cycleId);
    }

    private AsmLine findLine(Jwt jwt, String cycleId, String fertCode) {
        LinesResponse response = moderation.listLines(jwt, cycleId, fertCode, 1, MAX_PAGE_SIZE);
        return response.lines().stream()
                .filter(line -> line.fertCode().equals(fertCode))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("ERR_FERT_NOT_FOUND",
                        "FERT " + fertCode + " is not in the assigned cluster and vertical."));
    }

    private ResponseEntity<AsmLine> latestLineAfterPersistenceConflict(Jwt jwt, String cycleId,
                                                                        String fertCode, String ifMatch,
                                                                        RuntimeException exception) {
        AsmLine current = findLine(jwt, cycleId, fertCode);
        if (etag(current).equals(normalizedEtag(ifMatch))) {
            throw exception;
        }
        return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED).eTag(etag(current)).body(current);
    }

    private static String normalizedEtag(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            return null;
        }
        String tag = ifMatch.trim();
        if (tag.length() >= 2 && tag.startsWith("\"") && tag.endsWith("\"")) {
            tag = tag.substring(1, tag.length() - 1);
        }
        return tag.matches("v\\d+") ? "\"" + tag + "\"" : null;
    }

    private void requireVerticalBody(Jwt jwt, String cycleId, VerticalRequest request) {
        if (request == null || request.vertical() == null) {
            throw ApiException.badRequest("ERR_VERTICAL_REQUIRED", "The assigned vertical is required.");
        }
        requireAssignedVertical(contexts.resolve(jwt, cycleId), request.vertical());
    }

    private static void requireAssignedVertical(AsmCycleContext context, String vertical) {
        if (vertical == null || context.vertical().getCode() == null
                || !context.vertical().getCode().equalsIgnoreCase(vertical)) {
            throw ApiException.forbidden("ERR_ASM_SCOPE", "The requested vertical does not match the assigned vertical.");
        }
    }

    private static String etag(AsmLine line) {
        return "\"v" + line.version() + "\"";
    }
}
