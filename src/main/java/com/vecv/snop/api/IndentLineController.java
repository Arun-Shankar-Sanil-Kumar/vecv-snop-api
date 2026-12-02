package com.vecv.snop.api;

import com.vecv.snop.api.dto.IndentDtos.AddIndentLineRequest;
import com.vecv.snop.api.dto.IndentDtos.CellBatchSaveRequest;
import com.vecv.snop.api.dto.IndentDtos.CellSaveRequest;
import com.vecv.snop.api.dto.IndentDtos.FertOptions;
import com.vecv.snop.api.dto.IndentDtos.IndentBatchResult;
import com.vecv.snop.api.dto.IndentDtos.IndentCell;
import com.vecv.snop.api.dto.IndentDtos.IndentLine;
import com.vecv.snop.api.dto.IndentDtos.IndentLinePage;
import com.vecv.snop.service.IdentityService;
import com.vecv.snop.service.IndentCommandService;
import com.vecv.snop.service.IndentReadService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dealers/{dealerId}/cycles/{cycleId}/indent-lines")
public class IndentLineController {

    private final IdentityService identities;
    private final IndentReadService indentRead;
    private final IndentCommandService indentCommands;

    public IndentLineController(IdentityService identities,
                                IndentReadService indentRead,
                                IndentCommandService indentCommands) {
        this.identities = identities;
        this.indentRead = indentRead;
        this.indentCommands = indentCommands;
    }

    @GetMapping
    public IndentLinePage listDealerIndentLines(@AuthenticationPrincipal Jwt jwt,
                                                @PathVariable String dealerId,
                                                @PathVariable String cycleId,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "50") int size,
                                                @RequestParam(defaultValue = "lineId,asc") String sort,
                                                @RequestParam(required = false) String search,
                                                @RequestParam(defaultValue = "true") boolean includeReference,
                                                @RequestParam(required = false) List<String> collapsedGroups) {
        identities.authorize(jwt, dealerId);
        if (page < 0 || size < 1 || size > 500) {
            throw com.vecv.snop.api.error.ApiException.badRequest("ERR_BAD_PAGING",
                    "page must be >= 0 and size must be between 1 and 500.");
        }
        return indentRead.list(dealerId, cycleId, search, includeReference, collapsedGroups, page, size, sort);
    }

    @GetMapping("/fert-options")
    public FertOptions listFertOptions(@AuthenticationPrincipal Jwt jwt,
                                       @PathVariable String dealerId,
                                       @PathVariable String cycleId,
                                       @RequestParam(required = false) String search) {
        identities.authorize(jwt, dealerId);
        return indentRead.fertOptions(dealerId, cycleId, search);
    }

    @PostMapping
    public ResponseEntity<IndentLine> addDealerIndentLine(@AuthenticationPrincipal Jwt jwt,
                                                          @PathVariable String dealerId,
                                                          @PathVariable String cycleId,
                                                          @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                          @Valid @RequestBody AddIndentLineRequest request) {
        identities.authorize(jwt, dealerId);
        IndentLine line = indentCommands.addLine(dealerId, cycleId, request, idempotencyKey);
        return ResponseEntity.created(URI.create("/dealers/" + dealerId + "/cycles/" + cycleId
                + "/indent-lines/" + line.lineId())).body(line);
    }

    @PutMapping("/batch")
    public ResponseEntity<IndentBatchResult> batchUpdateDealerIndentCells(@AuthenticationPrincipal Jwt jwt,
                                                                          @PathVariable String dealerId,
                                                                          @PathVariable String cycleId,
                                                                          @Valid @RequestBody CellBatchSaveRequest request) {
        identities.authorize(jwt, dealerId);
        IndentBatchResult result = indentCommands.batch(dealerId, cycleId, request);
        return ResponseEntity.status(result.rejected().isEmpty()
                ? org.springframework.http.HttpStatus.OK
                : org.springframework.http.HttpStatus.MULTI_STATUS).body(result);
    }

    @PutMapping("/{lineId}/cells/{periodId}")
    public IndentCell updateDealerIndentCell(@AuthenticationPrincipal Jwt jwt,
                                             @PathVariable String dealerId,
                                             @PathVariable String cycleId,
                                             @PathVariable String lineId,
                                             @PathVariable String periodId,
                                             @Valid @RequestBody CellSaveRequest request) {
        identities.authorize(jwt, dealerId);
        return indentCommands.saveCell(dealerId, cycleId, lineId, periodId, request);
    }
}
