import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt', 'r') as f:
    content = f.read()

# For image
old_img = """            OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                .setInputData(workDataOf(
                    "jobId" to jobId,
                    "inputUri" to inputUri.toString(),
                    "enhancementType" to selectedEnhancementType.value.name
                ))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()"""
new_img = """            val constraints = androidx.work.Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            OneTimeWorkRequestBuilder<ImageEnhancementWorker>()
                .setInputData(workDataOf(
                    "jobId" to jobId,
                    "inputUri" to inputUri.toString(),
                    "enhancementType" to selectedEnhancementType.value.name
                ))
                .setConstraints(constraints)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()"""
if old_img in content:
    content = content.replace(old_img, new_img)

# For video
old_vid = """            OneTimeWorkRequestBuilder<VideoEnhancementWorker>()
                .setInputData(workDataOf(
                    "jobId" to jobId,
                    "inputUri" to inputUri.toString(),
                    "videoEnhancementType" to selectedVideoType.value.name
                ))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()"""
new_vid = """            OneTimeWorkRequestBuilder<VideoEnhancementWorker>()
                .setInputData(workDataOf(
                    "jobId" to jobId,
                    "inputUri" to inputUri.toString(),
                    "videoEnhancementType" to selectedVideoType.value.name
                ))
                .setConstraints(androidx.work.Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()"""
if old_vid in content:
    content = content.replace(old_vid, new_vid)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/EnhancementSelectionViewModel.kt', 'w') as f:
    f.write(content)
