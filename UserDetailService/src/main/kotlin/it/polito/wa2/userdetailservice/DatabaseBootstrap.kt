package it.polito.wa2.userdetailservice.bootstrap

import it.polito.wa2.userdetailservice.repositories.UserRepository
import org.slf4j.LoggerFactory
import org.springframework.boot.CommandLineRunner
import org.springframework.stereotype.Component

@Component
class DatabaseBootstrap(
    private val userRepository: UserRepository
) : CommandLineRunner {

    private val logger = LoggerFactory.getLogger(DatabaseBootstrap::class.java)
    private val seedEmail = "mario.rossi@example.com"

    override fun run(vararg args: String?) {
        val user = userRepository.findByEmail(seedEmail)
        if (user != null) {
            val id = user.id
            logger.info("Initial user id: {}", id)
        } else {
            logger.warn("Seed user with email {} not found in DB", seedEmail)
        }
    }
}
