package com.openradar.repository.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("gh_repository")
public class RepositoryEntity {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long githubRepoId;
    private String fullName;
    private String ownerName;
    private String repoName;
    private String htmlUrl;
    private String description;
    private String homepage;
    private String primaryLanguage;
    private Long starsCount;
    private Long forksCount;
    private Long watchersCount;
    private Long openIssuesCount;
    private Boolean isFork;
    private Boolean isArchived;
    private Boolean isDisabled;
    private String licenseSpdx;
    private LocalDateTime githubCreatedAt;
    private LocalDateTime githubUpdatedAt;
    private LocalDateTime githubPushedAt;
    private LocalDateTime lastMetadataSyncedAt;
    private String dataStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getGithubRepoId() { return githubRepoId; }
    public void setGithubRepoId(Long githubRepoId) { this.githubRepoId = githubRepoId; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = ownerName; }
    public String getRepoName() { return repoName; }
    public void setRepoName(String repoName) { this.repoName = repoName; }
    public String getHtmlUrl() { return htmlUrl; }
    public void setHtmlUrl(String htmlUrl) { this.htmlUrl = htmlUrl; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getHomepage() { return homepage; }
    public void setHomepage(String homepage) { this.homepage = homepage; }
    public String getPrimaryLanguage() { return primaryLanguage; }
    public void setPrimaryLanguage(String primaryLanguage) { this.primaryLanguage = primaryLanguage; }
    public Long getStarsCount() { return starsCount; }
    public void setStarsCount(Long starsCount) { this.starsCount = starsCount; }
    public Long getForksCount() { return forksCount; }
    public void setForksCount(Long forksCount) { this.forksCount = forksCount; }
    public Long getWatchersCount() { return watchersCount; }
    public void setWatchersCount(Long watchersCount) { this.watchersCount = watchersCount; }
    public Long getOpenIssuesCount() { return openIssuesCount; }
    public void setOpenIssuesCount(Long openIssuesCount) { this.openIssuesCount = openIssuesCount; }
    public Boolean getIsFork() { return isFork; }
    public void setIsFork(Boolean isFork) { this.isFork = isFork; }
    public Boolean getIsArchived() { return isArchived; }
    public void setIsArchived(Boolean isArchived) { this.isArchived = isArchived; }
    public Boolean getIsDisabled() { return isDisabled; }
    public void setIsDisabled(Boolean isDisabled) { this.isDisabled = isDisabled; }
    public String getLicenseSpdx() { return licenseSpdx; }
    public void setLicenseSpdx(String licenseSpdx) { this.licenseSpdx = licenseSpdx; }
    public LocalDateTime getGithubCreatedAt() { return githubCreatedAt; }
    public void setGithubCreatedAt(LocalDateTime githubCreatedAt) { this.githubCreatedAt = githubCreatedAt; }
    public LocalDateTime getGithubUpdatedAt() { return githubUpdatedAt; }
    public void setGithubUpdatedAt(LocalDateTime githubUpdatedAt) { this.githubUpdatedAt = githubUpdatedAt; }
    public LocalDateTime getGithubPushedAt() { return githubPushedAt; }
    public void setGithubPushedAt(LocalDateTime githubPushedAt) { this.githubPushedAt = githubPushedAt; }
    public LocalDateTime getLastMetadataSyncedAt() { return lastMetadataSyncedAt; }
    public void setLastMetadataSyncedAt(LocalDateTime lastMetadataSyncedAt) { this.lastMetadataSyncedAt = lastMetadataSyncedAt; }
    public String getDataStatus() { return dataStatus; }
    public void setDataStatus(String dataStatus) { this.dataStatus = dataStatus; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}

