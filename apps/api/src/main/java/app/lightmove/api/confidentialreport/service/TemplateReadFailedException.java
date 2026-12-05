package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.TemplateReadFailure;

/** A template that cannot be read for a reason the admin can act on, recorded on its version. */
class TemplateReadFailedException extends RuntimeException {

    private final TemplateReadFailure failure;

    TemplateReadFailedException(TemplateReadFailure failure, String detail) {
        super(detail);
        this.failure = failure;
    }

    TemplateReadFailure failure() {
        return failure;
    }
}
