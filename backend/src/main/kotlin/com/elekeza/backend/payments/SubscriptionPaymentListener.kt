package com.elekeza.backend.payments

/**
 * Told about every confirmed M-Pesa payment whose reference starts with
 * [PREFIX]. Implemented by the billing module, so payments does not depend on it.
 */
interface SubscriptionPaymentListener {
    fun onConfirmed(transaction: MpesaTransaction, receipt: String?)

    companion object {
        /** "SUB-<invoice id>". Safaricom allows 12 characters in a reference. */
        const val PREFIX = "SUB-"
    }
}
