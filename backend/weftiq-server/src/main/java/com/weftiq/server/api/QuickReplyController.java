package com.weftiq.server.api;

import com.weftiq.core.persistence.entity.AgentEntity;
import com.weftiq.core.persistence.entity.QuickReplyEntity;
import com.weftiq.core.quickreply.QuickReplyService;
import com.weftiq.core.quickreply.QuickReplyService.CreateQuickReplyCommand;
import com.weftiq.core.quickreply.QuickReplyService.UpdateQuickReplyCommand;
import com.weftiq.server.auth.AuthContext;
import com.weftiq.server.auth.RequireRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 坐席快捷回复短语查询与管理接口。
 */
@RestController
@RequestMapping("/api/v1/quick-replies")
@ConditionalOnProperty(prefix = "weftiq.persistence", name = "enabled", havingValue = "true", matchIfMissing = true)
public class QuickReplyController {

    private final QuickReplyService quickReplyService;

    public QuickReplyController(QuickReplyService quickReplyService) {
        this.quickReplyService = quickReplyService;
    }

    @GetMapping
    public List<QuickReplyView> list(@RequestParam(name = "keyword", required = false) String keyword) {
        return quickReplyService.listQuickReplies(keyword).stream()
                .map(QuickReplyView::from)
                .toList();
    }

    @PostMapping
    @RequireRole("admin")
    @ResponseStatus(HttpStatus.CREATED)
    public QuickReplyView create(@Valid @RequestBody CreateQuickReplyRequest request) {
        AgentEntity current = AuthContext.requireCurrentAgent();
        QuickReplyEntity created = quickReplyService.createQuickReply(new CreateQuickReplyCommand(
                request.shortcut(),
                request.title(),
                request.content(),
                request.category(),
                current.getId()
        ));
        return QuickReplyView.from(created);
    }

    @PatchMapping("/{id}")
    @RequireRole("admin")
    public QuickReplyView update(
            @PathVariable("id") Long id,
            @Valid @RequestBody UpdateQuickReplyRequest request
    ) {
        QuickReplyEntity updated = quickReplyService.updateQuickReply(id, new UpdateQuickReplyCommand(
                request.shortcut(),
                request.title(),
                request.content(),
                request.category()
        ));
        return QuickReplyView.from(updated);
    }

    @DeleteMapping("/{id}")
    @RequireRole("admin")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable("id") Long id) {
        quickReplyService.deleteQuickReply(id);
    }

    public record CreateQuickReplyRequest(
            @NotBlank @Size(max = 32) String shortcut,
            @NotBlank @Size(max = 100) String title,
            @NotBlank @Size(max = 4000) String content,
            @Size(max = 64) String category
    ) {
    }

    public record UpdateQuickReplyRequest(
            @Size(max = 32) String shortcut,
            @Size(max = 100) String title,
            @Size(max = 4000) String content,
            @Size(max = 64) String category
    ) {
    }

    public record QuickReplyView(
            String id,
            String shortcut,
            String title,
            String content,
            String category,
            String createdBy,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        public static QuickReplyView from(QuickReplyEntity entity) {
            return new QuickReplyView(
                    String.valueOf(entity.getId()),
                    entity.getShortcut(),
                    entity.getTitle(),
                    entity.getContent(),
                    entity.getCategory(),
                    entity.getCreatedBy() != null ? String.valueOf(entity.getCreatedBy()) : null,
                    entity.getCreatedAt(),
                    entity.getUpdatedAt()
            );
        }
    }
}
