/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.scmcreation;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.jboss.pnc.api.enums.ResultStatus;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationRequest;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationResponse;
import org.jboss.pnc.api.reqour.dto.ReqourCallback;
import org.jboss.pnc.reqour.common.exceptions.InvalidProjectPathException;
import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitHubProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.model.GitHubProjectCreationResult;
import org.jboss.pnc.reqour.service.api.InternalSCMRepositoryCreationService;
import org.jboss.pnc.reqour.service.translation.GitHubTranslationService;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of {@link InternalSCMRepositoryCreationService} using GitHub as its provider.
 */
@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITHUB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitHubRepositoryCreationService implements InternalSCMRepositoryCreationService {

    private static final String GIT_SUFFIX = ".git";

    private final GitHubProviderConfig gitHubProviderConfig;
    private final GitHubApiService gitHubApiService;
    private final GitHubTranslationService gitHubTranslationService;

    @Inject
    public GitHubRepositoryCreationService(
            GitProvidersConfig gitProvidersConfig,
            GitHubApiService gitHubApiService,
            GitHubTranslationService gitHubTranslationService) {
        this.gitHubProviderConfig = gitProvidersConfig.github();
        this.gitHubApiService = gitHubApiService;
        this.gitHubTranslationService = gitHubTranslationService;
    }

    @Override
    public InternalSCMCreationResponse createInternalSCMRepository(InternalSCMCreationRequest creationRequest) {
        String projectPathInsideInternalWorkspace = computeProjectPathInsideInternalWorkspace(
                creationRequest.getProject());

        GitHubProjectCreationResult project = gitHubApiService
                .getOrCreateInternalRepository(projectPathInsideInternalWorkspace);
        return InternalSCMCreationResponse.builder()
                .readonlyUrl(
                        InternalSCMRepositoryCreationService.completeTemplateWithProjectPath(
                                gitHubProviderConfig.readOnlyTemplate(),
                                projectPathInsideInternalWorkspace))
                .readwriteUrl(
                        InternalSCMRepositoryCreationService.completeTemplateWithProjectPath(
                                gitHubProviderConfig.readWriteTemplate(),
                                projectPathInsideInternalWorkspace))
                .status(project.status())
                .callback(ReqourCallback.builder().status(ResultStatus.SUCCESS).id(creationRequest.getTaskId()).build())
                .build();
    }

    @Override
    public String computeProjectPathInsideInternalWorkspace(String projectPath) {
        log.info(
                "Computing project path inside the internal organization ({}) for the project: {}",
                gitHubProviderConfig.internalOrganizationName(),
                projectPath);
        Project parsedProjectPath = parseProjectPath(projectPath);

        String adjustedProjectPath = gitHubTranslationService
                .adjustRepositoryName(
                        parsedProjectPath.repository(),
                        parsedProjectPath.organization(),
                        gitHubProviderConfig.internalOrganizationName());
        log.info("Computed project path is: {}", adjustedProjectPath);
        return adjustedProjectPath;
    }

    /**
     * Parse the organization and repository from the provided project path.
     *
     * @param projectPath provided project path, e.g. 'project-ncl/pnc'
     * @return parsed representation of the project
     */
    static Project parseProjectPath(String projectPath) {
        if (projectPath.endsWith(GIT_SUFFIX)) {
            projectPath = projectPath.replace(GIT_SUFFIX, "");
        }

        String[] projectPathSplit = projectPath.split("/", 3);

        if (projectPathSplit.length == 1) {
            return new Project(null, projectPath);
        }

        if (projectPathSplit.length == 2) {
            return new Project(projectPathSplit[0], projectPathSplit[1]);
        }

        throw new InvalidProjectPathException(
                String.format("Invalid project path given: '%s'. Expecting at most 1 '/'.", projectPath));
    }

    /**
     * Representation of a project as its organization and the repository inside the organization.
     *
     * @param organization a **single** organization, in which a repository is located, e.g. 'pnc-workspace'
     * @param repository specific repository
     */
    record Project(String organization, String repository) {
    }
}
