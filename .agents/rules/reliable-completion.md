---
trigger: always_on
description: Universal 40-minute execution limit with mandatory alternative task completion across all commands, processes, builds, tests, workflows, and background tasks.
---

# Terminal and Command Execution Rules — Reliable Completion & Strict 40-Minute Limit

## 1. Command execution

- Execute shell, Gradle, CLI, Python, package-manager, and all other commands non-interactively whenever the command supports a safe non-interactive mode.
- Use `--yes`, `-y`, `--non-interactive`, or `--no-input` only when supported by that specific command.
- Never add confirmation flags blindly to commands that may delete files, overwrite data, change Git history, or perform irreversible actions.
- Never wait indefinitely for manual stdin input. If a command requires user input, stop and report exactly what input or authorization is required.
- Prefer explicit arguments, configuration files, and documented environment variables over interactive prompts.
- Capture the command, working directory, start time, exit code, stdout, stderr, process ID, and relevant log location.

## 2. Pagers and output

- Prevent interactive pagers and editors from blocking execution.
- Use `GIT_PAGER=cat`, `PAGER=cat`, and `CI=true` where appropriate.
- For Git commands, prefer explicit non-interactive options such as `--no-pager`.
- Configure commands to produce readable output without ANSI control sequences when possible.
- Do not suppress errors or redirect all output to null.
- If output is redirected to a log, inspect the log and report the actual exit code.

## 3. Strict 40-minute execution limit, proactive control, and recovery

### 3.1 Absolute 40-minute execution limit & universal scope

- **Universal Rule**: No individual command, script, shell process, background process, build, test, task, job, or other executable operation may run continuously for more than 40 minutes.
- This applies universally across:
  - Command type (CLI, Gradle, Python, Bash, PowerShell, Node.js, etc.)
  - Programming language and runtime environment
  - Operating system (Windows, Linux, macOS)
  - Terminal or shell (PowerShell, Command Prompt, bash, zsh)
  - Task complexity and workload size
  - Whether the process runs in the foreground or background
  - Whether the process was started by Antigravity, a skill, an agent, a workflow script, or a subprocess
  - Whether the process is waiting, scanning, compiling, testing, downloading, analyzing, processing, or performing another operation
- **Scope of Application**:
  This rule strictly applies across all operations, including:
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
- **No other permanent exceptions are permitted under any circumstances.** Do not introduce any other permanent exceptions.

### 3.2 Proactive execution control (~35-minute checkpoint)

- Do not wait until the 40-minute boundary to begin handling a long-running operation.
- Implement proactive execution control with a planned execution deadline of approximately 35 minutes, leaving sufficient time to:
  1. Inspect current execution status and resource consumption.
  2. Save useful progress, intermediate outputs, and test reports.
  3. Preserve stdout, stderr, and relevant log files.
  4. Create a continuation checkpoint recording the exact state of work.
  5. Safely terminate the affected execution before it exceeds 40 minutes.
- The absolute maximum continuous execution time remains 40 minutes.
- If the execution environment, harness, or tool enforces a shorter timeout, follow the shorter timeout.

### 3.3 Mandatory alternative execution strategy (no task abandonment)

- If a command or background process is approaching the 40-minute limit and has not completed, do not allow it to continue indefinitely.
- Never merely terminate the command and report that the task timed out or was abandoned.
- Execute the mandatory 9-step alternative execution protocol:
  1. **Determine Objective**: Determine what the command was intended to accomplish.
  2. **Audit Work**: Identify the completed work and remaining work.
  3. **Preserve State**: Preserve the useful results and current progress.
  4. **Stop Safely**: Stop the affected execution safely before it exceeds 40 minutes.
  5. **Decompose Work**: Divide the remaining work into smaller, independently executable tasks.
  6. **Shorter Executions**: Execute those tasks through multiple shorter commands or background processes.
  7. **Checkpoints**: Use checkpoints and resumable processing where appropriate.
  8. **Alternative Method**: If the original approach is unsuitable, select another technically valid method that achieves the same intended result.
  9. **Continue to Completion**: Continue until the original instruction is fully completed and verified.
- The alternative method must preserve the original task's meaning, required functionality, quality, safety, and acceptance criteria.
- Do not merely terminate the command and report that the task timed out.

### 3.4 Progress monitoring and verifiable indicators

For long-running commands, record:
- Command and working directory.
- Start time and elapsed wall-clock time.
- Process ID (PID) and background task ID, if available.
- Log file path and last meaningful output timestamp.
- Current build/test stage.
- Last verified completed step.

Meaningful verifiable progress includes:
- A Gradle task advancing to the next compilation or packaging stage.
- Compilation units or individual test cases completing.
- Test reports, build outputs, or intermediate artifacts being produced or updated.
- An asset or model inspection advancing through identifiable files.
- An image experiment completing and producing a real output file.
- A measurable, logged reduction in remaining work units.
- A verified, persisted change in task state.

*Note*: CPU activity, memory allocation, an open socket, or repeated identical log lines alone do not prove meaningful progress. Even when demonstrable progress is being made, the command remains subject to the absolute 40-minute limit and proactive 35-minute control.

### 3.5 Safe termination and recovery before the limit

When an operation approaches the 40-minute limit or becomes genuinely stalled:
1. Save stdout, stderr, logs, test reports, and intermediate artifacts immediately.
2. Record the process/task ID and last verified state in the task ledger.
3. Identify the cause of the delay (e.g. oversized batch, slow I/O, deadlock, lock contention).
4. Preserve all completed implementation and compilation work.
5. Terminate only the affected command or process safely (e.g., via process ID or task cancellation).
6. Do not kill unrelated Java, Gradle, emulator, or ADB processes.
7. Correct the strategy before retrying.
8. Resume from the last verified checkpoint using smaller, decomposed steps.

### 3.6 No blind command restarts

If an execution reaches the limit or stalls:
- Do not repeatedly restart the same command using the same unsuitable approach.
- Do not create duplicate background processes.
- Do not leave previous attempts running.
- Do not restart from the beginning if completed work can be safely reused.
- Analyze why the command exceeded the limit and change the execution strategy.
- A retry must use a smaller scope, resumable stage, different implementation, or another meaningful alternative when the previous execution exceeded the limit.
- Normally allow at most two retries of an operation, and each retry must employ an altered, smaller-scope strategy.

### 3.7 Durable task ledger and completion tracking

Maintain a durable task ledger and clear record throughout execution containing:
- Original task objective
- Completed stages with verifiable evidence
- Remaining stages
- Current execution identifier (PID/task ID)
- Failed, stalled, or timed-out commands and diagnosed causes
- Last successful checkpoint
- Next action / exact command
- Final verification status

After stopping an operation, continue from the ledger until every required acceptance criterion is verified.

### 3.8 Manual exception authorization policy

- The 40-minute execution limit remains active and enforced by default for every task.
- Only the project owner may explicitly authorize a particular command or process to exceed the limit by manually typing an instruction that clearly identifies the execution and grants the exception.
- Never infer permission to exceed the limit from:
  - The task being important
  - The command being difficult
  - A previous exception
  - An agent's recommendation
  - A skill's default behavior
  - A command being described as necessary
- An exception applies solely to the specific execution explicitly authorized. It never permanently disables the rule.

## 4. Gradle and Android builds

- Use readable Gradle output:
  `--stacktrace --console=plain`
- Use `--info` or `--debug` only when needed to diagnose a failure.
- Do not automatically force `--no-daemon` for every Gradle command.
- Prefer the existing healthy Gradle daemon for normal development builds.
- Use `--no-daemon` when isolation, memory recovery, or a diagnosed daemon problem justifies it.
- Do not kill all Java processes or all Gradle daemons indiscriminately.
- Do not delete Gradle caches, build directories, or lock files while a build may still be using them.
- If a Gradle command fails, inspect the first meaningful error and the final failure summary before retrying.
- Split large test suites or multi-module builds into smaller diagnostic groups or individual tasks when the full suite approaches execution thresholds.
- Never report tests as passed unless the command completed successfully and the test result was inspected.

## 5. Background processes and unbounded execution prohibition

- **No Unbounded Background Processes**: Every background process must have a defined execution deadline (maximum 40 minutes, with proactive 35-minute control) and a reliable way to determine whether it is still running.
- Do not launch a background process and forget about it.
- Do not allow a child process, subprocess, worker, script, or detached task to continue running beyond the limit simply because its parent terminal or command has exited.
- Track the actual execution process (PID, background TaskId, system process tree), not only the command that launched it.
- If a command launches multiple task-owned child processes, ensure that each process is governed by the same strict execution limit.
- Poll existing tasks instead of launching duplicate commands.
- Distinguish RUNNING, COMPLETED, FAILED, CANCELLED, and UNKNOWN states.
- If task status cannot be determined, investigate the process and logs before taking action.
- Do not claim completion merely because a task was launched in the background.
- The Android Emulator process and persistent ADB server daemon remain exempt.

## 6. Retry and recovery policy

- Retry only after identifying a likely transient failure or correcting the underlying issue.
- Use a bounded retry policy; normally no more than two retries for the same operation.
- Use verbose logging on a diagnostic retry, not as a substitute for investigating the original failure.
- Do not retry destructive or state-changing commands automatically.
- Preserve useful logs and intermediate evidence before any cleanup.
- If a command cannot be completed safely, report the blocker and continue with independent tasks where possible.

## 7. ClarityBoost project-specific protections

- Follow the ClarityBoost Master Project Charter and On-Device-First Architecture Charter.
- All image processing must remain on-device. Never upload user images, crops, masks, thumbnails, embeddings, intermediate images, or outputs.
- Preserve the existing repository, Git history, and working functionality.
- Verify branch, HEAD, and working tree before Git operations.
- Antigravity is the implementation and Git writer; REA performs research and independent audit.
- Never force-push, rewrite history, or recreate the deleted backup directory.
- Use only the existing ClarityBoost Android Studio emulator `emulator-5554`, SDK, and ADB environment.
- Do not kill the ADB server or emulator merely to recover a stalled command. Diagnose first.
- The Android Emulator process and persistent ADB server daemon are the only permanent exceptions to the 40-minute execution limit.
- Never remove model files, replace dependencies, or change model delivery without dependency analysis, tests, visual validation, rollback protection, and owner approval.
- Keep the base APK target below 150 MB and optimize processing toward approximately one minute on validated supported workloads without sacrificing stability or truthful quality claims.

## 8. Task completion requirement

- The 40-minute rule is an execution constraint, **not a task cancellation policy**.
- The original task must remain active until all required work is completed.
- If a task requires many short commands or background processes, use as many as necessary.
- Do not sacrifice required functionality, completeness, or quality merely to reduce the number of commands or make a command finish faster.
- Do not claim completion until the actual required outcome has been achieved and verified.
- Complete every task fully through controlled, shorter, resumable executions or alternative implementations.
- The execution must never be allowed to hang indefinitely merely because the original command was taking too long.
- For every substantial task:
  1. Execute the required work.
  2. Inspect the actual output.
  3. Verify exit codes, outputs, and relevant tests.
  4. Resolve failures rather than hiding them.
  5. Report what was implemented, what was verified, and what remains blocked.

## 9. Implementation completeness and no-missed-requirements rule

- Before implementation, convert the user's prompt into a numbered acceptance checklist.
- Preserve every explicit requirement, constraint, target, and requested deliverable.
- Do not silently omit requirements because a command failed, timed out, approached a limit, or was split into smaller steps.
- Maintain a durable implementation ledger and update it after every completed stage.
- Each requirement must be marked:
  `NOT STARTED`,
  `IN PROGRESS`,
  `IMPLEMENTED NOT VERIFIED`,
  `VERIFIED`,
  or `BLOCKED`.
- A requirement may be marked `VERIFIED` only when supported by actual source, test, runtime, visual, or other appropriate evidence.
- When an execution is stopped at the 35/40-minute limit, resume from the last verified checkpoint.
- When a task is split into multiple commands or background processes, treat those commands as parts of the same original task.
- Do not declare the overall task complete until all required acceptance criteria are verified.
- If a genuine external blocker prevents completion, state the exact blocker, evidence, and remaining work. Continue all independent work that can safely proceed.
- Never replace requested implementation with only a report, plan, checklist, or future-work recommendation when implementation is possible within the current task.
