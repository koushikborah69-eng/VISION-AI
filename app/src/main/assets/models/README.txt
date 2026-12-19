Bundled On-Device Object Detection Model — VISION AI
======================================================

File: efficientdet_lite0.tflite
Model Name: EfficientDet Lite0 V1 (with TFLite Metadata & PostProcess)
Source: TensorFlow Lite Task Library / TensorFlow Model Garden
URL: https://storage.googleapis.com/download.tensorflow.org/models/tflite/task_library/object_detection/android/lite-model_efficientdet_lite0_detection_metadata_1.tflite
License: Apache License 2.0
Size: 4,563,519 bytes (~4.35 MB)

Tensor Contract:
- Input[0]:  serving_default_images:0 — [1, 320, 320, 3], UINT8 (raw RGB 0..255)
- Output[0]: StatefulPartitionedCall:3 — location / bounding boxes [1, 25, 4] (ymin, xmin, ymax, xmax) normalized [0..1]
- Output[1]: StatefulPartitionedCall:2 — category / class indices [1, 25] (0-based, maps to labelmap.txt)
- Output[2]: StatefulPartitionedCall:1 — score / confidence [1, 25] [0..1]
- Output[3]: StatefulPartitionedCall:0 — number of detections [1] (FLOAT32)

Labels:
- File: labelmap.txt (90 COCO entries extracted from embedded model metadata; "???" marks unused COCO ID slots)

Custom Models:
You can also import additional compatible 4-output SSD / EfficientDet-Lite
(.tflite FlatBuffer with TFL3 header, UINT8/INT8/FLOAT32 RGB input) models
at runtime from the in-app Model Management screen.
