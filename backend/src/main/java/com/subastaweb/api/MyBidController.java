package com.subastaweb.api;

import com.subastaweb.api.dto.MyBidResponse;
import com.subastaweb.application.MyBidService;
import com.subastaweb.security.SessionUser;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bids")
public class MyBidController {

    private final MyBidService service;

    public MyBidController(MyBidService service) {
        this.service = service;
    }

    @GetMapping("/mine")
    public List<MyBidResponse> mine(
            @AuthenticationPrincipal SessionUser user) {
        return service.listMine(user == null ? null : user.id());
    }
}
