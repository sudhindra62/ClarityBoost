package com.clarityboost.app.ai

import com.clarityboost.app.domain.model.VideoEnhancementType

object FfmpegFilterBuilder {

    fun buildFilter(type: VideoEnhancementType): String {
        return when (type) {
            VideoEnhancementType.SHARPEN -> 
                "unsharp=luma_msize_x=5:luma_msize_y=5:luma_amount=1.5,eq=contrast=1.1:saturation=1.2"
            VideoEnhancementType.DENOISE -> 
                "hqdn3d=luma_spatial=3:chroma_spatial=2:luma_tmp=4,unsharp=3:3:0.5:3:3:0.0"
            VideoEnhancementType.BRIGHT -> 
                "eq=brightness=0.07:contrast=1.15:gamma=1.05:saturation=1.1,unsharp=3:3:0.4"
            VideoEnhancementType.COLOR_BOOST -> 
                "eq=saturation=1.5:contrast=1.05,hue=s=1.4,unsharp=3:3:0.3"
            VideoEnhancementType.HDR_LOOK -> 
                "eq=contrast=1.25:saturation=1.35:gamma=0.92,unsharp=5:5:0.7,vignette=angle=PI/5"
            VideoEnhancementType.SMOOTH -> 
                "smartblur=lr=1.0:ls=-1.0:lt=-4.0:cr=0.8:cs=-0.2:ct=-2.0,eq=contrast=1.05:saturation=1.1"
        }
    }
}
