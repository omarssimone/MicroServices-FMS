package it.polito.wa2.aiprocessingservice.kafka

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.KotlinModule
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*
import org.springframework.kafka.core.DefaultKafkaConsumerFactory
import org.springframework.kafka.support.serializer.JsonDeserializer

class KafkaConsumerConfigTest {

    @Test
    fun `consumerFactory contains provided bootstrap servers and group id`() {
        val bootstrap = "broker.example:9092"
        val group = "test-group"
        val cfg = KafkaConsumerConfig(bootstrap, group)

        val factory = cfg.consumerFactory()
        assertNotNull(factory)
        assertTrue(factory is DefaultKafkaConsumerFactory<*, *>)

        val df = factory as DefaultKafkaConsumerFactory<*, *>
        val configs = df.configurationProperties

        assertEquals(bootstrap, configs[ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG])
        assertEquals(group, configs[ConsumerConfig.GROUP_ID_CONFIG])
        assertEquals(org.apache.kafka.common.serialization.StringDeserializer::class.java, configs[ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG])
        assertEquals(org.springframework.kafka.support.serializer.JsonDeserializer::class.java, configs[ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG])
    }

    @Test
    fun `JsonDeserializer can deserialize FileUploadEventDTO produced by ObjectMapper`() {
        val mapper = ObjectMapper().registerModule(KotlinModule.Builder().build())
        val original = FileUploadEventDTO(
            fileId = "fid",
            fileVersionId = "vid",
            filename = "n",
            contentType = "text/plain",
            ownerUserId = "ownerX"
        )
        val json = mapper.writeValueAsBytes(original)

        val deser = JsonDeserializer(FileUploadEventDTO::class.java).apply {
            addTrustedPackages("it.polito.wa2.*")
            setUseTypeHeaders(false)
            setRemoveTypeHeaders(true)
        }

        val result = deser.deserialize("topic", json)
        assertNotNull(result)
        assertEquals(original, result)
    }

    @Test
    fun `kafkaListenerContainerFactory uses the consumerFactory`() {
        val cfg = KafkaConsumerConfig("b:9092", "g")
        val factory = cfg.kafkaListenerContainerFactory()
        assertNotNull(factory.consumerFactory)
    }
}
