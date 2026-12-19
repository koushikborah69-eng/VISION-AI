package com.visionai.smartcamera.domain.logic

object CocoLabels {
    /**
     * Exact 90-entry COCO label map matching the bundled EfficientDet-Lite0 V1
     * metadata (app/src/main/assets/models/labelmap.txt).
     * "???" marks unused COCO category ID slots and is skipped by post-processing.
     */
    val EFFICIENTDET_COCO_90_LABELS: List<String> = listOf(
        "person", "bicycle", "car", "motorcycle", "airplane", "bus", "train", "truck", "boat",
        "traffic light", "fire hydrant", "???", "stop sign", "parking meter", "bench",
        "bird", "cat", "dog", "horse", "sheep", "cow", "elephant", "bear", "zebra", "giraffe",
        "???", "backpack", "umbrella", "???", "???", "handbag", "tie", "suitcase", "frisbee",
        "skis", "snowboard", "sports ball", "kite", "baseball bat", "baseball glove", "skateboard",
        "surfboard", "tennis racket", "bottle", "???", "wine glass", "cup", "fork", "knife",
        "spoon", "bowl", "banana", "apple", "sandwich", "orange", "broccoli", "carrot", "hot dog",
        "pizza", "donut", "cake", "chair", "couch", "potted plant", "bed", "???", "dining table",
        "???", "???", "toilet", "???", "tv", "laptop", "mouse", "remote", "keyboard",
        "cell phone", "microwave", "oven", "toaster", "sink", "refrigerator", "???", "book",
        "clock", "vase", "scissors", "teddy bear", "hair drier", "toothbrush"
    )

    val COCO_80_LABELS: List<String> = EFFICIENTDET_COCO_90_LABELS.filter { it != "???" }

    fun isPlaceholderLabel(label: String): Boolean {
        val trimmed = label.trim()
        return trimmed.isEmpty() || trimmed == "???" || trimmed.equals("background", ignoreCase = true)
    }

    fun resolveLabel(classIndex: Int, customLabels: List<String>? = null): String {
        val activeList = customLabels?.takeIf { it.isNotEmpty() } ?: EFFICIENTDET_COCO_90_LABELS
        return activeList.getOrNull(classIndex)?.trim()
            ?: "object_$classIndex"
    }
}
