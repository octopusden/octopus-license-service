package org.octopusden.octopus.license.files.impl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.octopusden.octopus.license.files.COMMONS_IO
import org.octopusden.octopus.license.files.REACT
import org.octopusden.octopus.license.files.SLF4J
import org.octopusden.octopus.license.files.lib
import org.octopusden.octopus.license.files.notice
import org.octopusden.octopus.license.notices.model.NoticeOutcome

/** Design, Decision 16: the block, byte for byte. */
class HoldersBlockTest {
    @Test
    @DisplayName("each library's name line with a colon, then its holders indented by two, or its label in words")
    fun block() {
        assertEquals(
            "commons-io (commons-io:commons-io:2.11.0):\n" +
                "  Copyright 2002-2021 The Apache Software Foundation\n" +
                "  Copyright 2020 Jane Doe\n" +
                "react (pkg:npm/react@18.2.0):\n" +
                "  No copyright notice in its license files or source code.\n" +
                "slf4j-api (org.slf4j:slf4j-api:1.7.36):\n" +
                "  No copyright notice in its license files; its source code is not published.\n" +
                "foo (pkg:npm/foo@1.0.0):\n" +
                "  Its package could not be read; no copyright notice was checked.",
            HoldersBlock.render(
                listOf(
                    lib(COMMONS_IO) to notice("Copyright 2002-2021 The Apache Software Foundation", "Copyright 2020 Jane Doe"),
                    lib(REACT) to notice(),
                    lib(SLF4J) to notice(outcome = NoticeOutcome.NO_SOURCES),
                    lib("pkg:npm/foo@1.0.0") to notice(outcome = NoticeOutcome.UNKNOWN),
                ),
            ),
        )
    }
}
