import re

with open('/app/applet/app/src/main/java/com/clarityboost/app/ai/TfLiteUpscaler.kt', 'r') as f:
    content = f.read()

old_gpu = """                        try {
                            val gpuDelegateClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegate")
                            val optionsClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegateFactory\\$Options")
                            val gpuDelegate = gpuDelegateClass.getDeclaredConstructor(optionsClass).newInstance(bestOptions)
                            
                            val addDelegateMethod = Interpreter.Options::class.java.getMethod("addDelegate", org.tensorflow.lite.Delegate::class.java)
                            addDelegateMethod.invoke(options, gpuDelegate)
                        } catch (e: UnsupportedOperationException) {
                            options.setNumThreads(4)
                            analytics.logEvent("tflite_gpu_fallback_mali", Bundle())
                        } catch (e: IllegalStateException) {
                            options.setNumThreads(4)
                            analytics.logEvent("tflite_gpu_fallback_mali", Bundle())
                        }"""

new_gpu = """                        try {
                            val gpuDelegateClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegate")
                            val optionsClass = Class.forName("org.tensorflow.lite.gpu.GpuDelegateFactory\\$Options")
                            val gpuDelegate = gpuDelegateClass.getDeclaredConstructor(optionsClass).newInstance(bestOptions)
                            
                            val addDelegateMethod = Interpreter.Options::class.java.getMethod("addDelegate", org.tensorflow.lite.Delegate::class.java)
                            addDelegateMethod.invoke(options, gpuDelegate)
                        } catch (e: Exception) {
                            options.setNumThreads(4)
                            analytics.logEvent("tflite_gpu_fallback_mali", Bundle())
                        }"""

content = content.replace(old_gpu, new_gpu)

with open('/app/applet/app/src/main/java/com/clarityboost/app/ai/TfLiteUpscaler.kt', 'w') as f:
    f.write(content)
