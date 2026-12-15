package com.subastaweb.api;

import com.subastaweb.api.dto.AdminUserResponse;
import com.subastaweb.api.dto.PageResponse;
import com.subastaweb.application.AdminQueryService;
import com.subastaweb.application.AuctionHistoryView;
import com.subastaweb.domain.User;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** T4-13 y T4-14. Todo /api/v1/admin/** exige rol ADMIN (SecurityConfig): sin sesión 401, USER 403. */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminQueryController {

    private final AdminQueryService queryService;

    public AdminQueryController(AdminQueryService queryService) {
        this.queryService = queryService;
    }

    /** T4-13: historial de decisiones (contrato S4: GET /admin/auctions/{id}/reviews) de moderación de una subasta. */
    @GetMapping("/auctions/{id}/reviews")
    public AuctionHistoryView auctionHistory(@PathVariable Long id) {
        return queryService.auctionHistory(id);
    }

    /** T4-14: usuarios paginados sin credenciales. */
    @GetMapping("/users")
    public PageResponse<AdminUserResponse> users(@RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        Page<User> result = queryService.listUsers(page, size);
        return PageResponse.of(result, result.getContent().stream().map(AdminUserResponse::from).toList());
    }
}
