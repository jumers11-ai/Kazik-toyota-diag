package com.kazik.toyotadiag.catalog

data class CatalogVehicle(
    val region: String,
    val vehicleType: Int,
    val name: String,
    val installSetIds: List<Int>
)

data class CatalogEcu(
    val categoryId: Int,
    val ecuKey: String,
    val name: String,
    val databaseName: String,
    val supportMode: String,
    val transportKind: String,
    val requestAddress: String?
)

data class ChoiceOption(val value: String, val name: String)

/** One adaptation/calibration item (Techstream "Customize" entry), bit-exact per vehicle. */
data class CustomizationItem(
    val itemId: Int,
    val groupId: Int,
    val groupName: String,
    val itemName: String,
    val targetCategoryId: Int,
    val ecuName: String,
    val writeDid: Int?,
    val currentBitStart: Int?,
    val currentBitEnd: Int?,
    val writeBitStart: Int?,
    val writeBitEnd: Int?,
    val mergeMode: String?,
    val choices: List<ChoiceOption>
)

data class CatalogDtcInfo(
    val code: String,
    val description: String,
    val comment: String,
    val failure: String,
)
