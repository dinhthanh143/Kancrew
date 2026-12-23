package com.kancrew.board;

import com.kancrew.board.dto.MyTaskResponse;
import com.kancrew.common.ApiResponse;
import com.kancrew.common.PageResponse;
import com.kancrew.security.AuthenticatedUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/my-tasks")
public class MyTasksController {

    private final MyTasksService myTasksService;

    public MyTasksController(MyTasksService myTasksService) {
        this.myTasksService = myTasksService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<MyTaskResponse>>> listMyTasks(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(defaultValue = "ALL") String filter,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                myTasksService.listMyTasks(principal.userId(), filter, q, page, size)
        ));
    }
}
