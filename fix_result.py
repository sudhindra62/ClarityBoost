with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt', 'r') as f:
    lines = f.readlines()

new_lines = []
for line in lines:
    if 'InlineVideoPlayer(' in line:
        new_lines.append(line)
        continue
    if 'uri = android.net.Uri.parse(' in line and 'InlineVideoPlayer' not in line:
        if 'modifier =' in line:
             pass # this shouldn't happen
        else:
             line = line.split('uri = android.net.Uri.parse(')[0] + 'uri = android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""),\n'
    elif 'afterImageUrl =' in line:
        line = line.split('afterImageUrl =')[0] + 'afterImageUrl = if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: "",\n'
    elif 'viewModel.shareImage(' in line:
        line = line.split('viewModel.shareImage(')[0] + 'viewModel.shareImage(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context, job.fileType == "video") },\n'
    elif 'viewModel.shareToWhatsApp(' in line:
        line = line.split('viewModel.shareToWhatsApp(')[0] + 'viewModel.shareToWhatsApp(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context) },\n'
    elif 'viewModel.shareToInstagram(' in line:
        line = line.split('viewModel.shareToInstagram(')[0] + 'viewModel.shareToInstagram(android.net.Uri.parse(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl ?: ""), context) },\n'

    new_lines.append(line)

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/screens/ResultScreen.kt', 'w') as f:
    f.writelines(new_lines)
