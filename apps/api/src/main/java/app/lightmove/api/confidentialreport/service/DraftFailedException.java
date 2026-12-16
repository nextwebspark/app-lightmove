package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportFailure;

/** A draft that cannot be made for a reason the researcher can act on, recorded as the report's failure. */
class DraftFailedException extends RuntimeException {

    private final ReportFailure failure;

    DraftFailedException(ReportFailure failure, String detail) {
        super(detail);
        this.failure = failure;
    }

    ReportFailure failure() {
        return failure;
    }
}
