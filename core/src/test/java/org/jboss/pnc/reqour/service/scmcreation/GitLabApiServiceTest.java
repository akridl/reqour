/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.scmcreation;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class GitLabApiServiceTest {

    @Test
    void parseSubGroupParts_singleOrganization_onlyLastPartSet() {
        GitLabApiService.SubGroup expected = new GitLabApiService.SubGroup(null, "org");

        GitLabApiService.SubGroup actual = GitLabApiService.parseSubGroupParts("org");

        assertThat(actual).isEqualTo(expected);
    }

    @Test
    void parseSubGroupParts_multiPartOrganization_parsesBothParts() {
        GitLabApiService.SubGroup expected = new GitLabApiService.SubGroup("org/suborg", "subsuborg");

        GitLabApiService.SubGroup actual = GitLabApiService.parseSubGroupParts("org/suborg/subsuborg");

        assertThat(actual).isEqualTo(expected);
    }
}