package com.proj.hslnav.core.database.internal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Migration3To4Test {
    private val before = exportedTables(version = 3)
    private val after = exportedTables(version = 4)

    @Test
    fun existingTablesAreUnchanged() {
        assertTrue(before.isNotEmpty())
        before.forEach { (name, statements) -> assertEquals(name, statements, after[name]) }
    }

    @Test
    fun newTablesAreCreatedAsInTheExportedSchema() {
        assertEquals((after - before.keys).values.flatten(), Migration3To4.statements)
    }
}
