package org.cubexmc.manager

/** How a redeem attempt ended, so that a caller never reports success for a refused redeem. */
enum class RedeemOutcome {
    /** The power was granted and the gem went back into the world. */
    REDEEMED,

    /** Nothing changed. The player was already told why, or another plugin cancelled the event and owns the message. */
    REJECTED,

    /** Nothing changed and nothing was said: no usable gem in hand, or the set is incomplete. */
    NOT_READY,
}
