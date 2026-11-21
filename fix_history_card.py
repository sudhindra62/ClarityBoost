with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/components/HistoryItemCard.kt', 'r') as f:
    content = f.read()

content = content.replace('.data(job.originalFileUrl)', '.data(if (job.isLocalJob && job.originalLocalUri != null) job.originalLocalUri else job.originalFileUrl)')
content = content.replace('!job.enhancedFileUrl.isNullOrEmpty()', '!(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl).isNullOrEmpty()')
content = content.replace('.data(job.enhancedFileUrl)', '.data(if (job.isLocalJob && job.localEnhancedPath != null) job.localEnhancedPath else job.enhancedFileUrl)')

with open('/app/applet/app/src/main/java/com/clarityboost/app/presentation/components/HistoryItemCard.kt', 'w') as f:
    f.write(content)
