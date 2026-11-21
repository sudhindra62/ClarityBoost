import os

files = [
    "app/src/main/java/com/clarityboost/app/data/enhancement/LocalImageEnhancer.kt",
    "app/src/main/java/com/clarityboost/app/ai/OrtUpscaler.kt",
    "app/src/main/java/com/clarityboost/app/ai/OrtFaceRestorer.kt",
    "app/src/main/java/com/clarityboost/app/data/enhancement/EnhancementAlgorithms.kt",
    "app/src/main/java/com/clarityboost/app/data/enhancement/SceneAnalyzer.kt",
    "app/src/main/java/com/clarityboost/app/worker/ImageEnhancementWorker.kt",
    "app/src/main/java/com/clarityboost/app/domain/usecase/EnhancementUseCase.kt",
    "app/src/main/java/com/clarityboost/app/pipeline/LocalProcessingPipeline.kt",
    "app/src/main/java/com/clarityboost/app/data/enhancement/DeviceCapabilityManager.kt",
    "app/src/main/java/com/clarityboost/app/di/AppModule.kt",
    "app/build.gradle.kts",
    "app/src/main/AndroidManifest.xml"
]

with open("SURGICAL_INTEGRATION_DUMP_2.md", "w") as out:
    for f in files:
        out.write(f"### {f}\n")
        out.write("```" + ("kotlin" if f.endswith(".kt") else "gradle" if f.endswith(".kts") else "xml") + "\n")
        if os.path.exists(f):
            with open(f, "r") as infile:
                out.write(infile.read())
        else:
            out.write("FILE NOT FOUND")
        out.write("\n```\n\n")

