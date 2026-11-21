with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'r') as f:
    content = f.read()

content = content.replace('''    fun downloadToGallery(userId: String, isVideo: Boolean) {
        val jobId = currentJobId ?: return
        viewModelScope.launch {''', '''    fun downloadToGallery(userId: String, isVideo: Boolean, isLocalJob: Boolean = false) {
        val jobId = currentJobId ?: return
        if (isLocalJob) {
            _downloadState.value = DownloadState.SAVED
            return
        }
        viewModelScope.launch {''')

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/viewmodel/ResultViewModel.kt', 'w') as f:
    f.write(content)
