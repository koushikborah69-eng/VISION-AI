VISION AI On-Device Detection Models Directory

Place a compatible TensorFlow Lite / LiteRT SSD object detection model (.tflite) here before building, OR import a .tflite model directly at runtime via the in-app Model Management screen.

Recommended model format:
- Filename: ssd_mobilenet_v1_coco.tflite (or efficientdet_lite0.tflite)
- Input tensor: [1, 300, 300, 3] (or [1, 320, 320, 3])
- Output tensors (standard 4-output SSD signature):
  0: boxes [1, N, 4] (ymin, xmin, ymax, xmax normalized)
  1: classes [1, N]
  2: scores [1, N]
  3: count [1]
