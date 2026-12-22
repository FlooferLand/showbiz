package com.flooferland.showbiz.models

import com.flooferland.showbiz.items.ColanderItem
import com.flooferland.showbiz.renderers.base.DefaultedArmorGeoModel
import com.flooferland.showbiz.utils.rl
import software.bernie.geckolib.animation.AnimationState

class ColanderModel : DefaultedArmorGeoModel<ColanderItem>(rl("colander")) {
    override fun setCustomAnimations(animatable: ColanderItem, instanceId: Long, animationState: AnimationState<ColanderItem>) {
        super.setCustomAnimations(animatable, instanceId, animationState)
    }
}
