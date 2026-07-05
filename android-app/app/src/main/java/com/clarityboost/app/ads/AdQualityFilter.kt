package com.clarityboost.app.ads

/**
 * AdQualityFilter
 * 
 * To block competitor apps and sensitive categories, you must configure this in the AdMob Console, 
 * as AdMob SDK does not provide client-side API to block specific domains or categories for eCPM reasons.
 * 
 * Instructions to set up Category & Competitor Blocking in AdMob Console:
 * 1. Log in to AdMob (apps.admob.com)
 * 2. Go to "Blocking controls" in the left sidebar.
 * 3. Select "App level" and click on your application.
 * 4. To block competitors:
 *    a) Click on "Advertiser URLs".
 *    b) Enter the domains of competitors like:
 *       - remini.ai
 *       - capcut.com
 *       - vmake.ai
 *    c) Click "Block URLs".
 * 
 * 5. To block sensitive categories:
 *    a) Click on "Sensitive categories".
 *    b) Toggle to block categories such as:
 *       - Dating
 *       - Gambling & Betting (18+)
 *       - Alcohol
 *       - Weight Loss
 *       - Cosmetic Procedures
 * 
 * 6. To block general low-quality categories (Annoying ads):
 *    a) Click on "General categories".
 *    b) Review the sub-categories, blocking any that you deem too distracting (e.g. misleading downloads, get-rich-quick).
 * 
 * 7. By doing this, you force the ad network to serve higher quality, more relevant ads (like games, shopping, tech), 
 *    which often convert better and result in a higher eCPM and better user experience.
 */
object AdQualityFilter {
    // This is a configuration-only class, actual filtering happens via the AdMob Console.
}
