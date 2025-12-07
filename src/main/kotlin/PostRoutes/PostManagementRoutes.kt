package com.example.PostRoutes

import com.example.ObjectDatabase.*
import com.example.dto.*
import io.ktor.http.*
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.http.content.streamProvider
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.response.*
import io.ktor.server.request.*
import io.ktor.server.routing.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.javatime.CurrentTimestamp
import org.jetbrains.exposed.sql.transactions.transaction
import java.io.File

fun Route.postManagementRoutes() {

    val uploadDir = File("uploads").apply { if (!exists()) mkdirs() }

    authenticate("auth-jwt") {

        // ================= СОЗДАНИЕ =======================(исправлен)
        post("/posts") {
            val principal = call.principal<JWTPrincipal>()
            val userId = principal?.getClaim("userId", Int::class)
                ?: return@post call.respond(HttpStatusCode.Unauthorized, MessageResponseWithChat("No user ID"))

            val multipart = call.receiveMultipart()
            var contentText: String? = null
            var imageUrl: String? = null

            multipart.forEachPart { part ->
                when (part) {
                    is PartData.FormItem -> if (part.name == "contentText") contentText = part.value
                    is PartData.FileItem -> {
                        val bytes = part.streamProvider().readBytes()
                        val fileName = "${userId}_${System.currentTimeMillis()}_${part.originalFileName}"
                        val file = File(uploadDir, fileName)
                        file.writeBytes(bytes)
                        imageUrl = "/uploads/$fileName"
                    }
                    else -> {}
                }
                part.dispose()
            }

            if (contentText.isNullOrBlank())
                return@post call.respond(HttpStatusCode.BadRequest, MessageResponseWithChat("Post content cannot be empty"))

            val postId = transaction {
                Posts.insert {
                    it[Posts.userId] = userId
                    it[Posts.contentText] = contentText!!
                    it[Posts.imageUrl] = imageUrl
                    it[createdAt] = CurrentTimestamp
                    it[updatedAt] = CurrentTimestamp
                } get Posts.id
            }

            call.respond(HttpStatusCode.Created, PostResponseDTO("Post created", postId))
        }

        // ================= ИЗМЕНЕНИЕ ПОСТА ======================(исправлен)
        put("/posts/{id}") {

            val id = call.parameters["id"]?.toIntOrNull()
            if (id == null) {
                call.respond(HttpStatusCode.BadRequest, mapOf("message" to "Invalid ID"))
                return@put
            }

            val request = call.receive<PostUpdateRequest>()

            val updated = transaction {
                Posts.update({ Posts.id eq id }) {
                    it[contentText] = request.contentText
                }
            }

            if (updated == 0) {
                call.respond(HttpStatusCode.NotFound, mapOf("message" to "Post not found"))
                return@put
            }

            call.respond(mapOf("message" to "Post updated"))
        }


        // ================= УДАЛЕНИЕ ==========================(исправлен)
        delete("/posts/{id}") {

            val id = call.parameters["id"]?.toIntOrNull()
            if (id == null) {
                call.respond(HttpStatusCode.BadRequest, mapOf("message" to "Invalid ID"))
                return@delete
            }

            val deleted = transaction {
                Posts.deleteWhere { Posts.id eq id }
            }

            if (deleted == 0) {
                call.respond(HttpStatusCode.NotFound, mapOf("message" to "Post not found"))
                return@delete
            }

            call.respond(mapOf("message" to "Post deleted"))
        }

    }
}
