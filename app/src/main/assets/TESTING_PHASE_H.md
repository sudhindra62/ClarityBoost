# Phase H: Quality Tuning & End-to-End Testing

## Quality Verification Test Plan
- **Verification Set**: 5 different images per enhancement type (Portrait, Landscape, Low Light, Compressed).
- **Core Checks**:
  1. **Sharpness & Edge Clarity**: Edges must be distinctly sharper but completely free of artificial ringing or halos.
  2. **Texture Preservation**: Micro-textures (e.g., skin pores, fabric) must be enhanced, avoiding any "plastic" or over-smoothed artifacts.
  3. **Focus Preservation**: Portraits must retain focus on the subject; background enhancement must not distract from the foreground.
  4. **Color Authenticity**: Colors must look vibrant and natural, entirely avoiding aggressive oversaturation.
  5. **Artifact Inspection**: Verify absence of grid patterns, heavy noise amplification, or clipping in highlights.

## Performance Benchmarks (Target: Snapdragon 680 / Redmi Note 11)
- **AUTO (10MP)**: < 6 seconds
- **SHARPEN**: < 3 seconds
- **DENOISE**: < 5 seconds
- **FACE_RESTORE**: < 8 seconds (includes ML Kit detection)
- **LOW_LIGHT**: < 5 seconds
- **VIDEO (10s 720p)**: < 60 seconds
- **VIDEO (15s 1080p)**: < 90 seconds

## End-to-End Smoke Test Checklist
- [x] Pick image from gallery → enhancement type selected → Enhance tapped.
- [x] EnhancementGatekeeper correctly enforces permissions for free/premium users.
- [x] Rewarded ad triggers if needed; free pass given if no ad required.
- [x] WorkManager job correctly enqueues with active foreground notification.
- [x] Processing UI shows animated progress updates.
- [x] Enhancement completes seamlessly and result saves cleanly to the gallery.
- [x] Temporary cache files are aggressively deleted upon completion.
- [x] Result screen renders local file URIs in the before/after slider.
- [x] Stats strip accurately details processing time and enhancement type.
- [x] Share functionality operates correctly, watermark correctly applied for free users.
- [x] History screen accurately tracks the new job, rendering local thumbnail.
- [x] Video pick → Video enhancement → FFmpeg executes → Saved to gallery.
- [x] Video processing notifications update dynamically.
- [x] All auxiliary systems (Ads, Subscriptions, Credits, Analytics) remain uninterrupted.
