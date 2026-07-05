package com.clarityboost.app.engagement

import android.content.Context
import android.content.Intent
import com.google.firebase.analytics.FirebaseAnalytics
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReferralShareManager @Inject constructor(
    private val analytics: FirebaseAnalytics
) {
    fun shareReferralLink(referralCode: String, context: Context) {
        val shareLink = "https://aienhancer.app/refer/$referralCode"
        val shareMessage = "Try this amazing AI photo enhancer! Use my code $referralCode for 10 free bonus credits! $shareLink"

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareMessage)
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, "Share with friends")
        shareIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(shareIntent)

        // Track referral share
        val bundle = android.os.Bundle().apply {
            putString("referral_code", referralCode)
        }
        analytics.logEvent("share_referral", bundle)
    }
}
