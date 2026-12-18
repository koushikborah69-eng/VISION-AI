package com.visionai.smartcamera.domain.model

enum class ObjectCategory(
    val displayName: String,
    val hindiSingular: String,
    val hindiPlural: String,
    val isVehicle: Boolean = false
) {
    HUMAN("Human", "vyakti", "log"),
    CAR("Car", "car", "cars", isVehicle = true),
    BIKE("Bike", "bike", "bikes", isVehicle = true),
    BUS("Bus", "bus", "buses", isVehicle = true),
    TRUCK("Truck", "truck", "trucks", isVehicle = true),
    ANIMAL("Animal", "jaanwar", "jaanwar"),
    BIRD("Bird", "pakshi", "pakshi"),
    FURNITURE("Furniture", "furniture", "furniture"),
    FOOD("Food", "khana", "khaane ki cheezein"),
    ELECTRONICS("Electronics", "electronic device", "electronic devices"),
    HOUSEHOLD("Household", "gharelu vastu", "gharelu vastuein"),
    TRAFFIC_SIGN("Traffic Sign", "traffic sign", "traffic signs"),
    OTHER("Object", "vastu", "vastuein");

    companion object {
        private val labelCategoryMap: Map<String, ObjectCategory> = mapOf(
            "person" to HUMAN,
            "human" to HUMAN,
            "pedestrian" to HUMAN,
            "car" to CAR,
            "automobile" to CAR,
            "bicycle" to BIKE,
            "motorcycle" to BIKE,
            "motorbike" to BIKE,
            "bike" to BIKE,
            "scooter" to BIKE,
            "bus" to BUS,
            "truck" to TRUCK,
            "van" to TRUCK,
            "train" to BUS,
            "dog" to ANIMAL,
            "cat" to ANIMAL,
            "horse" to ANIMAL,
            "sheep" to ANIMAL,
            "cow" to ANIMAL,
            "elephant" to ANIMAL,
            "bear" to ANIMAL,
            "zebra" to ANIMAL,
            "giraffe" to ANIMAL,
            "bird" to BIRD,
            "chair" to FURNITURE,
            "couch" to FURNITURE,
            "sofa" to FURNITURE,
            "bed" to FURNITURE,
            "dining table" to FURNITURE,
            "desk" to FURNITURE,
            "bench" to FURNITURE,
            "banana" to FOOD,
            "apple" to FOOD,
            "sandwich" to FOOD,
            "orange" to FOOD,
            "broccoli" to FOOD,
            "carrot" to FOOD,
            "hot dog" to FOOD,
            "pizza" to FOOD,
            "donut" to FOOD,
            "cake" to FOOD,
            "tv" to ELECTRONICS,
            "laptop" to ELECTRONICS,
            "mouse" to ELECTRONICS,
            "remote" to ELECTRONICS,
            "keyboard" to ELECTRONICS,
            "cell phone" to ELECTRONICS,
            "microwave" to ELECTRONICS,
            "oven" to ELECTRONICS,
            "toaster" to ELECTRONICS,
            "refrigerator" to ELECTRONICS,
            "bottle" to HOUSEHOLD,
            "wine glass" to HOUSEHOLD,
            "cup" to HOUSEHOLD,
            "fork" to HOUSEHOLD,
            "knife" to HOUSEHOLD,
            "spoon" to HOUSEHOLD,
            "bowl" to HOUSEHOLD,
            "potted plant" to HOUSEHOLD,
            "book" to HOUSEHOLD,
            "clock" to HOUSEHOLD,
            "vase" to HOUSEHOLD,
            "scissors" to HOUSEHOLD,
            "teddy bear" to HOUSEHOLD,
            "hair drier" to HOUSEHOLD,
            "toothbrush" to HOUSEHOLD,
            "backpack" to HOUSEHOLD,
            "umbrella" to HOUSEHOLD,
            "handbag" to HOUSEHOLD,
            "suitcase" to HOUSEHOLD,
            "traffic light" to TRAFFIC_SIGN,
            "stop sign" to TRAFFIC_SIGN,
            "parking meter" to TRAFFIC_SIGN
        )

        fun fromLabel(rawLabel: String): ObjectCategory {
            val normalized = rawLabel.trim().lowercase()
            return labelCategoryMap[normalized] ?: OTHER
        }

        fun typicalWidthMeters(category: ObjectCategory): Float? = when (category) {
            CAR -> 1.80f
            BUS -> 2.55f
            TRUCK -> 2.45f
            BIKE -> 0.78f
            HUMAN -> 0.50f
            TRAFFIC_SIGN -> 0.60f
            else -> null
        }
    }
}
