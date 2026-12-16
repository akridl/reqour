/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.config;

import java.util.List;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithParentName;

@ConfigMapping(prefix = ConfigConstants.GITHUB_APP_INSTALLATION_TOKEN_FAULT_TOLERANCE) // CDI
public interface ProjectPathRewritesConfig {

    @WithParentName
    Optional<List<RewriteRule>> rules();

    interface RewriteRule {

        String prefix();

        String replacer();
    }
}
