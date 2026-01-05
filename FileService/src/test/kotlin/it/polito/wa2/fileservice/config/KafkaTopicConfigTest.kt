package it.polito.wa2.fileservice.config

import org.apache.kafka.clients.admin.NewTopic
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.ApplicationContext

@SpringBootTest(classes = [KafkaTopicConfig::class])
class KafkaTopicConfigTest {

    @Autowired
    @Qualifier("fileUploadTopic")
    lateinit var topic: NewTopic

    @Autowired
    lateinit var ctx: ApplicationContext

    @Test
    fun `bean fileUploadTopic is created`() {
        assertNotNull(topic, "Bean fileUploadTopic should not be null")
    }

    @Test
    fun `fileUploadTopic has expected name partitions and replicas`() {
        assertEquals("file-upload.completed", topic.name(), "Topic name does not match")
        assertEquals(1, topic.numPartitions(), "Number of partition does not match")
        val replicasValue = topic.replicationFactor().toInt()
        assertEquals(1, replicasValue, "Number of replicas does not match")
    }

    @Test
    fun `fileUploadTopic bean is single and present in context`() {
        val topics = ctx.getBeansOfType(NewTopic::class.java)
        assertTrue(topics.isNotEmpty(), "No new bean NewTopic found in context")
        assertEquals(1, topics.size, "Only one NewTopic bean should be present in context")
    }

    @Test
    fun `fileUploadTopic properties are valid and positive`() {
        assertNotNull(topic, "The bean fileUploadTopic should not be null")
        assertEquals("file-upload.completed", topic.name(), "Topic name does not match")
        assertTrue(topic.numPartitions() > 0, "Number of partitions should be greater than 0")
        val replicasValue = topic.replicationFactor().toInt()
        assertTrue(replicasValue > 0, "Number of replicas should be greater than 0")
    }

    @Test
    fun `topic is instance of NewTopic`() {
        assertTrue(topic is NewTopic, "The bean fileUploadTopic should be an instance of NewTopic")
    }
}
