package com.vecv.snop.api.error;

import com.vecv.snop.api.dto.AsmDtos.AsmLine;
import org.springframework.http.HttpStatus;

public final class StaleAsmWriteException extends ApiException {

    private final AsmLine currentLine;

    public StaleAsmWriteException(AsmLine currentLine) {
        super(HttpStatus.PRECONDITION_FAILED, "ERR_ETAG_MISMATCH", "CONFLICT", false,
                "This line changed elsewhere. The current line is included in the response.", null);
        this.currentLine = currentLine;
    }

    public AsmLine getCurrentLine() {
        return currentLine;
    }
}