            // STEP 4 - Compression artifact detection
            // Simpler approach: detect blocking artifacts by comparing 8-pixel boundary gradients vs interior gradients
            var boundaryDiff = 0.0
            var interiorDiff = 0.0
            // Sample a center region to be fast
            val startY = max(0, gray.rows() / 2 - 128)
            val startX = max(0, gray.cols() / 2 - 128)
            val endY = min(gray.rows() - 1, startY + 256)
            val endX = min(gray.cols() - 1, startX + 256)
            
            val cropSize = (endY - startY) * (endX - startX)
            if (cropSize > 0) {
                val region = Mat(gray, org.opencv.core.Rect(startX, startY, endX - startX, endY - startY))
                val buffer = ByteArray(cropSize)
                region.get(0, 0, buffer)
                val width = endX - startX
                val height = endY - startY
                for (y in 0 until height - 1) {
                    for (x in 0 until width - 1) {
                        val p0 = buffer[y * width + x].toInt() and 0xFF
                        val px = buffer[y * width + x + 1].toInt() and 0xFF
                        val py = buffer[(y + 1) * width + x].toInt() and 0xFF
                        
                        val dx = Math.abs(p0 - px)
                        val dy = Math.abs(p0 - py)
                        
                        if ((startX + x) % 8 == 7) boundaryDiff += dx else interiorDiff += dx
                        if ((startY + y) % 8 == 7) boundaryDiff += dy else interiorDiff += dy
                    }
                }
                region.release()
            }
            
            val blockingArtifactScore = if (interiorDiff > 0) {
                 ((boundaryDiff / 2.0) / (interiorDiff / 14.0)).toFloat() - 1f
            } else 0f
            val hasCompressionArtifacts = blockingArtifactScore > 0.3f
