package example.specific

import example.events.{Event, Level}
import java.io.ByteArrayOutputStream
import java.time.Instant
import org.apache.avro.io.{DecoderFactory, EncoderFactory}
import org.apache.avro.specific.{SpecificDatumReader, SpecificDatumWriter}

@main def Main(): Unit = {
  val event = Event(Instant.ofEpochMilli(42), Level.ERROR, Map("host" -> "a1"), Seq(1, 2))
  val out = ByteArrayOutputStream()
  val encoder = EncoderFactory.get.binaryEncoder(out, null)
  SpecificDatumWriter[Event](Event.SCHEMA$).write(event, encoder)
  encoder.flush()
  val decoder = DecoderFactory.get.binaryDecoder(out.toByteArray, null)
  val read = SpecificDatumReader[Event](Event.SCHEMA$).read(null, decoder)
  println(s"${out.size} bytes: $read")
  assert(read == event)
}
