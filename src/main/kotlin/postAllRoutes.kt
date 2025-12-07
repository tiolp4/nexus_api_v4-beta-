package com.example

import com.example.PostRoutes.commentRoutes
import com.example.PostRoutes.postFeedRoutes
import com.example.PostRoutes.postLikeRoutes
import com.example.PostRoutes.postManagementRoutes
import com.example.PostRoutes.postViewRoutes
import com.example.routes.authRoutes
import com.example.routes.profileRoutes
import com.example.routes.publicUserRoutes
import io.ktor.server.routing.Route

fun Route.postAllRoutes() {
    postManagementRoutes()
    postViewRoutes()
    postLikeRoutes()
    postFeedRoutes()
    commentRoutes()
}
