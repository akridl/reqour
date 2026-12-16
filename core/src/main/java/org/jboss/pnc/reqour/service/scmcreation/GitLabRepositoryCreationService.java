/*
 * SPDX-FileCopyrightText: Copyright © 2024 Red Hat, Inc.
 * SPDX-License-Identifier: Apache-2.0
 */
package org.jboss.pnc.reqour.service.scmcreation;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import org.gitlab4j.api.models.Group;
import org.jboss.pnc.api.enums.InternalSCMCreationStatus;
import org.jboss.pnc.api.enums.ResultStatus;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationRequest;
import org.jboss.pnc.api.reqour.dto.InternalSCMCreationResponse;
import org.jboss.pnc.api.reqour.dto.ReqourCallback;
import org.jboss.pnc.reqour.config.ConfigConstants;
import org.jboss.pnc.reqour.config.GitLabProviderConfig;
import org.jboss.pnc.reqour.config.GitProvidersConfig;
import org.jboss.pnc.reqour.model.GitLabProjectCreationResult;
import org.jboss.pnc.reqour.service.api.InternalSCMRepositoryCreationService;

import io.quarkus.arc.lookup.LookupIfProperty;
import lombok.extern.slf4j.Slf4j;

/**
 * Implementation of {@link InternalSCMRepositoryCreationService} using GitLab as its provider.
 */
@ApplicationScoped
@LookupIfProperty(name = ConfigConstants.GITLAB_PROVIDER_ENABLED, stringValue = ConfigConstants.TRUE)
@Slf4j
public class GitLabRepositoryCreationService implements InternalSCMRepositoryCreationService {

    private static final String GIT_SUFFIX = ".git";

    private final GitLabProviderConfig gitLabProviderConfig;
    private final GitLabApiService gitlabApiService;
    private final GitLabProjectPathModifier projectPathModifier;

    @Inject
    public GitLabRepositoryCreationService(
            GitProvidersConfig gitProvidersConfig,
            GitLabApiService gitlabApiService,
            GitLabProjectPathModifier projectPathModifier) {
        this.gitLabProviderConfig = gitProvidersConfig.gitlab();
        this.gitlabApiService = gitlabApiService;
        this.projectPathModifier = projectPathModifier;
    }

    @Override
    public InternalSCMCreationResponse createInternalSCMRepository(InternalSCMCreationRequest creationRequest) {
        final String workspace = gitLabProviderConfig.workspaceName();
        final String projectPathInsideWorkspace = computeProjectPathInsideInternalWorkspace(
                creationRequest.getProject());
        final String fullWorkspacePath = workspace + "/" + projectPathInsideWorkspace;
        log.info("Full project path including PNC workspace ({}) is: '{}'", workspace, fullWorkspacePath);

        final Project project = parseProjectPath(fullWorkspacePath);
        final Group projectParent = gitlabApiService
                .getOrCreateSubgroups(project.organization);

        GitLabProjectCreationResult fetchedProjectResult = gitlabApiService.getOrCreateProject(
                project.repository(),
                projectParent.getId(),
                fullWorkspacePath);
        gitlabApiService.configureProtectedTags(
                fetchedProjectResult.project().getId(),
                fetchedProjectResult.status().equals(InternalSCMCreationStatus.SUCCESS_ALREADY_EXISTS));

        String projectReadonlyUrl = InternalSCMRepositoryCreationService.completeTemplateWithProjectPath(
                gitLabProviderConfig.readOnlyTemplate(),
                projectPathInsideWorkspace);
        String projectReadwriteUrl = InternalSCMRepositoryCreationService.completeTemplateWithProjectPath(
                gitLabProviderConfig.readWriteTemplate(),
                projectPathInsideWorkspace);
        log.debug("Readonly URL is: {}", projectReadonlyUrl);
        log.debug("Readwrite URL is: {}", projectReadwriteUrl);
        return InternalSCMCreationResponse.builder()
                .readonlyUrl(projectReadonlyUrl)
                .readwriteUrl(projectReadwriteUrl)
                .callback(ReqourCallback.builder().id(creationRequest.getTaskId()).status(ResultStatus.SUCCESS).build())
                .status(fetchedProjectResult.status())
                .build();
    }

    @Override
    public String computeProjectPathInsideInternalWorkspace(String projectPath) {
        log.info("Computing project path for the project: {}", projectPath);
        projectPath = projectPathModifier.adjustProjectPath(projectPath);
        Project parsedProjectPathInWorkspace = parseProjectPath(projectPath);

        String adjustedProjectPath = subgroupNameIsEmptyOrMatchesWorkspace(parsedProjectPathInWorkspace.organization())
                ? parsedProjectPathInWorkspace.repository()
                : projectPath;
        log.info(
                "Computed project path inside the internal workspace ({}) is: {}",
                gitLabProviderConfig.workspaceName(),
                adjustedProjectPath);
        return adjustedProjectPath;
    }

    private boolean subgroupNameIsEmptyOrMatchesWorkspace(String subgroupName) {
        return subgroupName == null || subgroupName.equals(gitLabProviderConfig.workspaceName());
    }

    static Project parseProjectPath(String projectPath) {
        if (projectPath.endsWith(GIT_SUFFIX)) {
            projectPath = projectPath.replace(GIT_SUFFIX, "");
        }

        int lastSlashIndex = projectPath.lastIndexOf('/');

        if (lastSlashIndex < 0) {
            return new Project(null, projectPath);
        }

        return new Project(projectPath.substring(0, lastSlashIndex), projectPath.substring(lastSlashIndex + 1));
    }

    /**
     * Representation of a project as its organization and the repository inside the organization.
     *
     * @param organization (sub)group, in which a repository is located, e.g. 'pnc-workspace', or
     *        'pnc-workspace/lightwell-builds'
     * @param repository specific repository
     */
    record Project(String organization, String repository) {
    }
}
