package com.visionai.smartcamera.domain.model

enum class ObjectCategory(
    val displayName: String,
    val hindiSingular: String,
    val hindiPlural: String,
    val isVehicle: Boolean = false
) {
    HUMAN("Human", "व्यक्ति", "लोग"),
    CAR("Car", "कार", "कारें", isVehicle = true),
    BIKE("Bike", "बाइक", "बाइक", isVehicle = true),
    BUS("Bus", "बस", "बसें", isVehicle = true),
    TRUCK("Truck", "ट्रक", "ट्रक", isVehicle = true),
    TRANSPORT("Transport", "वाहन", "वाहन", isVehicle = false),
    ANIMAL("Animal", "जानवर", "जानवर"),
    BIRD("Bird", "पक्षी", "पक्षी"),
    FURNITURE("Furniture", "फ़र्नीचर", "फ़र्नीचर"),
    FOOD("Food", "भोजन", "खाने की वस्तुएँ"),
    ELECTRONICS("Electronics", "इलेक्ट्रॉनिक उपकरण", "इलेक्ट्रॉनिक उपकरण"),
    HOUSEHOLD("Household", "घरेलू वस्तु", "घरेलू वस्तुएँ"),
    ACCESSORY("Accessory", "सामान", "सामान"),
    SPORTS("Sports", "खेल की वस्तु", "खेल की वस्तुएँ"),
    TRAFFIC_SIGN("Traffic Sign", "ट्रैफिक साइन", "ट्रैफिक साइन"),
    OTHER("Object", "वस्तु", "वस्तुएँ");

    companion object {
        /**
         * Complete mapping for all 80 valid COCO object classes supported by
         * the bundled EfficientDet-Lite0 model (labelmap.txt), plus safe synonym aliases.
         */
        private val labelCategoryMap: Map<String, ObjectCategory> = mapOf(
            // People
            "person" to HUMAN,
            "human" to HUMAN,
            "pedestrian" to HUMAN,
            // Road Vehicles (eligible for calibrated speed & distance)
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
            // Other Transport (air, rail, water)
            "airplane" to TRANSPORT,
            "train" to TRANSPORT,
            "boat" to TRANSPORT,
            // Traffic & Street Infrastructure
            "traffic light" to TRAFFIC_SIGN,
            "fire hydrant" to TRAFFIC_SIGN,
            "stop sign" to TRAFFIC_SIGN,
            "parking meter" to TRAFFIC_SIGN,
            // Animals & Birds
            "bird" to BIRD,
            "cat" to ANIMAL,
            "dog" to ANIMAL,
            "horse" to ANIMAL,
            "sheep" to ANIMAL,
            "cow" to ANIMAL,
            "elephant" to ANIMAL,
            "bear" to ANIMAL,
            "zebra" to ANIMAL,
            "giraffe" to ANIMAL,
            // Accessories
            "backpack" to ACCESSORY,
            "umbrella" to ACCESSORY,
            "handbag" to ACCESSORY,
            "tie" to ACCESSORY,
            "suitcase" to ACCESSORY,
            // Sports
            "frisbee" to SPORTS,
            "skis" to SPORTS,
            "snowboard" to SPORTS,
            "sports ball" to SPORTS,
            "kite" to SPORTS,
            "baseball bat" to SPORTS,
            "baseball glove" to SPORTS,
            "skateboard" to SPORTS,
            "surfboard" to SPORTS,
            "tennis racket" to SPORTS,
            // Furniture
            "bench" to FURNITURE,
            "chair" to FURNITURE,
            "couch" to FURNITURE,
            "sofa" to FURNITURE,
            "potted plant" to FURNITURE,
            "bed" to FURNITURE,
            "dining table" to FURNITURE,
            "desk" to FURNITURE,
            // Food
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
            // Electronics & Appliances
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
            // Household & Personal Items
            "bottle" to HOUSEHOLD,
            "wine glass" to HOUSEHOLD,
            "cup" to HOUSEHOLD,
            "fork" to HOUSEHOLD,
            "knife" to HOUSEHOLD,
            "spoon" to HOUSEHOLD,
            "bowl" to HOUSEHOLD,
            "toilet" to HOUSEHOLD,
            "sink" to HOUSEHOLD,
            "book" to HOUSEHOLD,
            "clock" to HOUSEHOLD,
            "vase" to HOUSEHOLD,
            "scissors" to HOUSEHOLD,
            "teddy bear" to HOUSEHOLD,
            "hair drier" to HOUSEHOLD,
            "toothbrush" to HOUSEHOLD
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
