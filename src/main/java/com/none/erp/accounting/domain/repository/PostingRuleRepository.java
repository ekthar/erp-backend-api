package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.PostingRule;

import java.util.List;
import java.util.Optional;

public interface PostingRuleRepository {

    Optional<PostingRule> findPostingRule(Long id, Long organizationId);
    Optional<PostingRule> findPostingRule(Long organizationId, String sourceType, String ruleKey);
    List<PostingRule> listPostingRules(Long organizationId, String sourceType);
    boolean existsPostingRule(Long organizationId, String sourceType, String ruleKey);
    PostingRule createPostingRule(PostingRule rule);
    Optional<PostingRule> updatePostingRule(PostingRule rule, Long expectedVersion);
}
