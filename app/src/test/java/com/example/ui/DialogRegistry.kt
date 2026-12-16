package com.example.ui

/**
 * Complete Robolectric test registry enumerating EVERY standalone dialog, sheet, and modal
 * primitive across the application with realistic domain fixtures in both English and Hindi.
 */
object DialogRegistry {
    fun entries(vmFor: (isHindi: Boolean) -> SchoolViewModel): List<DialogRegistryEntry> {
        val all = buildList {
            addAll(buildDialogRegistryBatch1(vmFor))
            addAll(buildDialogRegistryBatch2A())
            addAll(buildDialogRegistryBatch2B(vmFor))
            addAll(buildDialogRegistryBatch3A(vmFor))
            addAll(buildDialogRegistryBatch3B(vmFor))
        }
        val duplicateIds = all.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        require(duplicateIds.isEmpty()) {
            "Duplicate DialogRegistry ids found: $duplicateIds"
        }
        return all
    }
}
