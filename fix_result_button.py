with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt', 'r') as f:
    content = f.read()

content = content.replace('onClick = { viewModel.downloadToGallery(currentUser?.uid ?: "", job.fileType == "video", job.isLocalJob) }', 'onClick = { if (job.isLocalJob) { android.widget.Toast.makeText(context, "Already saved to gallery", android.widget.Toast.LENGTH_SHORT).show() } else { viewModel.downloadToGallery(currentUser?.uid ?: "", job.fileType == "video", job.isLocalJob) } }')

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt', 'w') as f:
    f.write(content)
