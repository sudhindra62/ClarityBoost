with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'r') as f:
    text = f.read()

# We only want the content up to `bundle.get(key) ?: ""` then append `            }\n        )\n    }` and then we find `object CrashRecoveryShown : AnalyticsEvent()` and grab everything from there until the first `object ThermalThrottleCount : AnalyticsEvent()` + `}`

custom_end = 'bundle.get(key) ?: ""'
idx = text.find(custom_end)
part1 = text[:idx + len(custom_end)] + "\n            }\n        )\n    }\n\n"

crash_rec = "object CrashRecoveryShown : AnalyticsEvent()"
idx2 = text.find(crash_rec, idx)
part2 = text[idx2:]

# Now let's trim part2 to only include the first block of the new events.
# find `object ThermalThrottleCount : AnalyticsEvent()`
thermal = "object ThermalThrottleCount : AnalyticsEvent()"
idx3 = part2.find(thermal)
if idx3 != -1:
    # also add a couple lines for the closing brace
    # find the next `}`
    idx4 = part2.find("}", idx3)
    if idx4 != -1:
        part2 = part2[:idx4+1]

with open('/app/applet/app/src/main/java/com/clarityboost/app/analytics/AnalyticsEvent.kt', 'w') as f:
    f.write(part1 + "    " + part2 + "\n")
