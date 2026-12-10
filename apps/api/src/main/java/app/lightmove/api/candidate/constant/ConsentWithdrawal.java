package app.lightmove.api.candidate.constant;

/** What a stop does to the consents still standing: withdraws them, or leaves them to the Declined answer it came with. */
public enum ConsentWithdrawal {
    WITHDRAW_STANDING,
    LEFT_TO_ANSWER
}
