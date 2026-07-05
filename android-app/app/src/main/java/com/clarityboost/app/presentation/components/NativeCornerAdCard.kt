package com.clarityboost.app.presentation.components

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdView

@Composable
fun NativeCornerAdCard(
    nativeAd: NativeAd?,
    isVisible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isVisible,
        enter = slideIn(initialOffset = { IntOffset(-it.width, it.height) }),
        exit = slideOut(targetOffset = { IntOffset(-it.width, it.height) }),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier
                .width(160.dp)
                .height(72.dp)
                .shadow(2.dp, RoundedCornerShape(8.dp)),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            if (nativeAd == null) {
                // Shimmer state
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                ) {
                    val transition = androidx.compose.animation.core.rememberInfiniteTransition()
                    val alpha by transition.animateFloat(
                        initialValue = 0.2f,
                        targetValue = 0.6f,
                        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                            animation = androidx.compose.animation.core.tween(1000),
                            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                        )
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)).background(Color.Gray.copy(alpha = alpha)))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Box(modifier = Modifier.height(12.dp).fillMaxWidth().clip(RoundedCornerShape(4.dp)).background(Color.Gray.copy(alpha = alpha)))
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(modifier = Modifier.height(10.dp).fillMaxWidth(0.7f).clip(RoundedCornerShape(4.dp)).background(Color.Gray.copy(alpha = alpha)))
                        }
                    }
                }
            } else {
                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        val adView = NativeAdView(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }

                        val container = RelativeLayout(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                        
                        val iconView = ImageView(context).apply {
                            id = View.generateViewId()
                        }
                        val iconParams = RelativeLayout.LayoutParams(
                            (40 * context.resources.displayMetrics.density).toInt(),
                            (40 * context.resources.displayMetrics.density).toInt()
                        ).apply {
                            addRule(RelativeLayout.ALIGN_PARENT_START)
                            addRule(RelativeLayout.CENTER_VERTICAL)
                            marginStart = (8 * context.resources.displayMetrics.density).toInt()
                        }
                        container.addView(iconView, iconParams)

                        val textLayout = LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                        }
                        
                        val headlineView = TextView(context).apply {
                            textSize = 12f
                            setTextColor(android.graphics.Color.BLACK)
                            setTypeface(null, android.graphics.Typeface.BOLD)
                            maxLines = 1
                        }
                        
                        val bodyView = TextView(context).apply {
                            textSize = 10f
                            setTextColor(android.graphics.Color.DKGRAY)
                            maxLines = 1
                        }

                        textLayout.addView(headlineView)
                        textLayout.addView(bodyView)
                        
                        val textParams = RelativeLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            addRule(RelativeLayout.END_OF, iconView.id)
                            addRule(RelativeLayout.CENTER_VERTICAL)
                            marginStart = (8 * context.resources.displayMetrics.density).toInt()
                            marginEnd = (16 * context.resources.displayMetrics.density).toInt()
                        }
                        container.addView(textLayout, textParams)
                        
                        val adLabel = TextView(context).apply {
                            text = "Ad"
                            textSize = 9f
                            setTextColor(android.graphics.Color.WHITE)
                            setBackgroundColor(android.graphics.Color.DKGRAY)
                            setPadding(
                                (4 * context.resources.displayMetrics.density).toInt(),
                                (2 * context.resources.displayMetrics.density).toInt(),
                                (4 * context.resources.displayMetrics.density).toInt(),
                                (2 * context.resources.displayMetrics.density).toInt()
                            )
                            val radiusPx = 4 * context.resources.displayMetrics.density
                            val shape = android.graphics.drawable.GradientDrawable().apply {
                                setCornerRadius(radiusPx)
                                setColor(android.graphics.Color.DKGRAY)
                            }
                            background = shape
                        }
                        
                        val adLabelParams = RelativeLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            addRule(RelativeLayout.ALIGN_PARENT_BOTTOM)
                            addRule(RelativeLayout.ALIGN_PARENT_END)
                            bottomMargin = (4 * context.resources.displayMetrics.density).toInt()
                            marginEnd = (4 * context.resources.displayMetrics.density).toInt()
                        }
                        container.addView(adLabel, adLabelParams)

                        adView.addView(container)
                        adView.headlineView = headlineView
                        adView.bodyView = bodyView
                        adView.iconView = iconView
                        adView.callToActionView = container 

                        adView
                    },
                    update = { adView ->
                        adView.setNativeAd(nativeAd)
                        
                        (adView.headlineView as? TextView)?.text = nativeAd.headline
                        (adView.bodyView as? TextView)?.text = nativeAd.body
                        
                        val iconDrawable = nativeAd.icon?.drawable
                        if (iconDrawable != null) {
                            (adView.iconView as? ImageView)?.let {
                                it.setImageDrawable(iconDrawable)
                                it.visibility = View.VISIBLE
                            }
                        } else {
                            // fallback to image
                            val firstImage = nativeAd.images.firstOrNull()?.drawable
                            if (firstImage != null) {
                                (adView.iconView as? ImageView)?.let {
                                    it.setImageDrawable(firstImage)
                                    it.visibility = View.VISIBLE
                                }
                            } else {
                                adView.iconView?.visibility = View.GONE
                            }
                        }
                    }
                )

                // Top right close button
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close Ad",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(16.dp)
                        .clickable { onDismiss() }
                )
            }
        }
        }
    }
}
