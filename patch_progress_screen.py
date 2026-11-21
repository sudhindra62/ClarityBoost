import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'r') as f:
    content = f.read()

old_work_logic = '''    val workManager = WorkManager.getInstance(context)
    val workInfos by workManager.getWorkInfosForUniqueWorkFlow("enhancement_$jobId").collectAsState(initial = emptyList())
    
    val workInfo = workInfos.firstOrNull()'''

new_work_logic = '''    val workManager = WorkManager.getInstance(context)
    val workStateRepository = remember { com.clarityboost.app.data.WorkStateRepository(context) }
    val workId by workStateRepository.getWorkIdForJob(jobId).collectAsState(initial = null)
    
    val workInfoFlow = remember(workId) {
        if (workId != null) {
            workManager.getWorkInfoByIdFlow(workId!!)
        } else {
            kotlinx.coroutines.flow.flowOf(null)
        }
    }
    val workInfo by workInfoFlow.collectAsState(initial = null)'''

content = content.replace(old_work_logic, new_work_logic)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ProcessingProgressScreen.kt', 'w') as f:
    f.write(content)
