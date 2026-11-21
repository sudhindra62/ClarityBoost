
## Adaptive Quality Engine
Added in: Phase 8.1

### Overview
Automatically selects enhancement intensity based on device capability.
Users never manually configure this.

### Tiers
| Tier | RAM | CPU | Label | Image Target | Video Target |
|------|-----|-----|-------|--------------|--------------|
| LOW_END | <4GB | ≤4 cores | Basic | ≤2s | ≤30s |
| MID_RANGE | 4-8GB | 6-8 cores | Standard | ≤5s | ≤60s |
| HIGH_END | >8GB | >8 cores | Premium | ≤10s | ≤120s |

### Downgrade Rules
- HOT thermal → downgrade one level
- SEVERE thermal → force LOW_END
- Battery < 20% → downgrade one level
- Downgrades are temporary — cache expires every 30 seconds

### What Scales Per Tier
- Sharpen strength: 0.9 / 1.15 / 1.3
- Texture recovery: 0.8 / 1.0 / 1.2
- Laplacian pyramid levels: 2 / 3 / 5
- Frequency separation: OFF / ON / ON
- Eye enhancement: OFF / ON / ON
- Temporal video: OFF / ON / ON
- Max video resolution: 720p / 1080p / 4K
- Max threads: 2 / 4 / all cores

### What NEVER Changes Per Tier
- Color science profiles
- Scene analysis detection types
- Portrait preservation rules
- Identity/face geometry preservation
- White balance correction
- Output quality style

### Future Upgrade Path
When cloud AI is enabled (revenue phase):
- LOW_END → still uses local processing (zero cost)
- MID_RANGE → optional cloud enhancement for premium users
- HIGH_END → full cloud AI pipeline for premium users
