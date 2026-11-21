with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt', 'r') as f:
    text = f.read()

analytics_logic = """
        if (tier != baseTier) {
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleOccurred(
                originalTier = baseTier.name,
                downgradedToTier = tier.name,
                thermalState = thermal.name
            ))
            analyticsManager.logEvent(AnalyticsEvent.ThermalThrottleCount)
        }
        return tier"""

text = text.replace("        return tier", analytics_logic, 1)

with open('/app/applet/app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt', 'w') as f:
    f.write(text)
