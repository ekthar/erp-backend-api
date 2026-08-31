package com.none.erp.accounting.presentation.rest;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.application.service.PostingRuleService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounting/posting-rules")
public class PostingRuleController {

    private final PostingRuleService postingRules;

    public PostingRuleController(PostingRuleService postingRules) {
        this.postingRules = postingRules;
    }

    @PostMapping
    @PreAuthorize("hasAuthority('accounting:manage')")
    public ResponseEntity<AccountingDto.PostingRuleResponse> createPostingRule(
            @Valid @RequestBody AccountingDto.CreatePostingRuleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(postingRules.create(request));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:manage')")
    public AccountingDto.PostingRuleResponse updatePostingRule(
            @PathVariable Long id, @Valid @RequestBody AccountingDto.UpdatePostingRuleRequest request) {
        return postingRules.update(id, request);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('accounting:read')")
    public AccountingDto.PostingRuleResponse getPostingRule(@PathVariable Long id) {
        return postingRules.get(id);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('accounting:read')")
    public List<AccountingDto.PostingRuleResponse> listPostingRules(
            @RequestParam(required = false) String sourceType) {
        return postingRules.list(sourceType);
    }
}
