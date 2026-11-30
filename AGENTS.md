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

## Universal Execution Constraint & Task Completion Directives

4. **Strict 40-Minute Execution Limit with Mandatory Alternative Task Completion**:
   - **Absolute Universal Limit**: No individual command, script, shell process, background process, build, test, task, job, or other executable operation may run continuously for more than 40 minutes under any circumstances.
   - **Universal Scope**: This applies universally across all command types (CLI, Gradle, Python, PowerShell, Node.js, etc.), programming languages, operating systems, foreground/background processes, whether started by Antigravity, a skill, an agent, or a script, and whether waiting, scanning, compiling, testing, downloading, analyzing, or processing.
   - **Scope of Application**:
     - Future tasks
     - Existing workflows
     - Agent-generated commands
     - Background execution
     - Build and test workflows
     - Repository operations
     - Research and reverse-engineering tasks
     - File-processing and storage-related commands
     - ClarityBoost Android development
   - **The Only Permanent Exceptions**:
     1. Android Emulator process (`emulator.exe` / `emulator-5554`)
     2. Persistent ADB server daemon (`adb server`)
     *No other permanent exceptions are permitted under any circumstances.*
   - **Proactive Execution Control (~35-minute checkpoint)**: Do not wait until the 40-minute boundary. Implement proactive control with a planned deadline of ~35 minutes, leaving sufficient time to inspect execution status, save useful progress, preserve logs/outputs, create a continuation checkpoint, and safely terminate before 40 minutes. Follow shorter environmental timeouts if enforced.
   - **Mandatory Alternative Execution Strategy (No Task Abandonment)**: The 40-minute limit is an execution constraint, NEVER a task cancellation policy. Tasks are never abandoned or timed out. When an execution approaches the limit or is stopped, execute the mandatory 9-step alternative protocol:
     1. *Determine Objective*: Determine what the command was intended to accomplish.
     2. *Audit Work*: Identify completed work and remaining work.
     3. *Preserve State*: Preserve useful results and current progress.
     4. *Stop Safely*: Stop the affected execution safely before it exceeds 40 minutes.
     5. *Decompose Work*: Divide remaining work into smaller, independently executable tasks.
     6. *Shorter Executions*: Execute those tasks through multiple shorter commands or background processes.
     7. *Checkpoints*: Use checkpoints and resumable processing where appropriate.
     8. *Alternative Method*: If the original approach is unsuitable, select another technically valid method that achieves the same intended result.
     9. *Continue to Completion*: Continue until the original instruction is fully completed and verified.
     The alternative method must preserve the original task's meaning, required functionality, quality, safety, and acceptance criteria.
   - **No Unbounded Background Processes**: Every background process must have a defined execution deadline (<= 40 minutes) and a reliable way to determine whether it is running. Do not launch and forget. Subprocesses and detached tasks must not outlive the limit simply because the parent exited.
   - **No Blind Command Restarts**: Never repeatedly restart the same command using the same timing-out approach. Do not create duplicate background processes. Analyze root causes and alter strategy (smaller scope, resumable stage, different technical implementation).
   - **Durable Task Ledger & Completion Tracking**: Maintain a durable record throughout execution: original task objective, completed stages with evidence, remaining stages, current execution identifier (PID/task ID), last successful checkpoint, next action, and final verification status. Complete every task fully; the execution must never be allowed to hang indefinitely.
   - **Manual Exception Authorization Policy**: The 40-minute limit remains active by default. Only the project owner may explicitly authorize a particular command or process to exceed the limit by manually typing an instruction clearly identifying the execution. Never infer permission from task importance, command difficulty, previous exceptions, agent recommendations, skill defaults, or necessity.
