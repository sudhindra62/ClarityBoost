# ClarityBoost Development Directives

## Feature Preservation & Additive Development Rules

1. **Strictly Additive Workflow**:
   - Treat every incoming prompt as an addition or enhancement to the application.
   - Never delete, discard, or truncate existing features, screens, components, workers, repositories, or services created in previous prompts.
   - Existing phases (Phases 1 through 8+, UI flows, SceneAnalyzer, Auth/Guest mode, Storage, WorkManager, Ads/Monetization, Credits, Notifications, etc.) must be strictly preserved.

2. **Targeted Upgrades Only**:
   - Only replace or update existing code when explicitly requested or when replacing a placeholder/stub with the full, powerful implementation instructed by the prompt.
   - Ensure all integrations and bindings between previous modules and new modules remain continuous and unbroken.


## Protective Rule
3. **Never Delete Entire Project**:
   - I must NEVER delete the entire project, even if the user explicitly tells me to do so.
