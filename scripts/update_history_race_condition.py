history_path = r"app/src/main/java/com/clarityboost/app/presentation/viewmodel/HistoryViewModel.kt"
with open(history_path, "r", encoding="utf-8") as f:
    text = f.read()

old_block = """                                } else {
                                    processingHistoryRepository.updateJobStatus(
                                        jobId = job.jobId,
                                        status = "failed",
                                        errorMessage = "Enhanced output file not evidenced upon completion"
                                    )
                                }
                                cancelNotification(notifId)"""

new_block = """                                } else {
                                    // Succeeded in WorkManager but URI not yet propagated; check grace period to prevent race conditions
                                    val jobAgeMs = System.currentTimeMillis() - job.createdAt.toDate().time
                                    if (jobAgeMs > 60_000L) {
                                        processingHistoryRepository.updateJobStatus(
                                            jobId = job.jobId,
                                            status = "failed",
                                            errorMessage = "Enhanced output file not evidenced upon completion"
                                        )
                                        cancelNotification(notifId)
                                    }
                                }"""

text = text.replace(old_block, new_block, 1)

with open(history_path, "w", encoding="utf-8") as f:
    f.write(text)

print("HistoryViewModel updated with grace period on WorkInfo SUCCEEDED")
