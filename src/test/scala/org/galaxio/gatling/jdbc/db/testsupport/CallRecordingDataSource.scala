package org.galaxio.gatling.jdbc.db.testsupport

import com.zaxxer.hikari.{HikariConfig, HikariDataSource}

import java.lang.reflect.{InvocationHandler, InvocationTargetException, Method, Proxy}
import java.sql.{CallableStatement, Connection}
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger
import scala.jdk.CollectionConverters._

/** What a [[CallRecordingDataSource]] saw of one `prepareCall`: the text the driver received, the positions bound as IN, the
  * positions registered as OUT and the positions read after the execution.
  */
final class RecordedCall(val sql: String) {
  private val boundIn      = new ConcurrentLinkedQueue[(Int, Any)]()
  private val registeredAs = new ConcurrentLinkedQueue[(Int, Int)]()
  private val readAt       = new ConcurrentLinkedQueue[Int]()
  val executions           = new AtomicInteger(0)

  private[testsupport] def bind(position: Int, value: Any): Unit       = boundIn.add(position -> value)
  private[testsupport] def register(position: Int, sqlType: Int): Unit = registeredAs.add(position -> sqlType)
  private[testsupport] def read(position: Int): Unit                   = readAt.add(position)

  def bound: Map[Int, Any]      = boundIn.asScala.toMap
  def registered: Map[Int, Int] = registeredAs.asScala.toMap
  def reads: List[Int]          = readAt.asScala.toList
}

/** Test-only HikariDataSource over H2 whose connections answer `prepareCall` with a statement that never calls a database.
  *
  * H2 registers no OUT parameter beyond position 1 and PostgreSQL shows no positions to the caller, so a call whose text and
  * positions must be read goes through this double. `getObject(position)` answers the position itself, which makes the position
  * each OUT value was read at visible in the result. Every other method of the connection reaches the real pooled connection,
  * and `getConnection` is counted.
  */
final class CallRecordingDataSource(cfg: HikariConfig) extends HikariDataSource(cfg) {

  private val calls    = new ConcurrentLinkedQueue[RecordedCall]()
  private val requests = new AtomicInteger(0)

  def recordedCalls: List[RecordedCall] = calls.asScala.toList
  def connectionRequests: Int           = requests.get()

  override def getConnection: Connection = {
    requests.incrementAndGet()
    val delegate = super.getConnection
    Proxy
      .newProxyInstance(
        classOf[Connection].getClassLoader,
        Array(classOf[Connection]),
        new InvocationHandler {
          override def invoke(proxy: AnyRef, method: Method, args: Array[AnyRef]): AnyRef = method.getName match {
            case "prepareCall" =>
              val call = new RecordedCall(args(0).asInstanceOf[String])
              calls.add(call)
              statement(call)
            case _             =>
              try method.invoke(delegate, args: _*)
              catch { case e: InvocationTargetException => throw e.getCause }
          }
        },
      )
      .asInstanceOf[Connection]
  }

  private def statement(call: RecordedCall): CallableStatement =
    Proxy
      .newProxyInstance(
        classOf[CallableStatement].getClassLoader,
        Array(classOf[CallableStatement]),
        new InvocationHandler {
          override def invoke(proxy: AnyRef, method: Method, args: Array[AnyRef]): AnyRef = method.getName match {
            case "registerOutParameter"                                                                              =>
              call.register(args(0).asInstanceOf[Integer], args(1).asInstanceOf[Integer])
              null
            case name if name.startsWith("set") && args != null && args.length >= 2 && args(0).isInstanceOf[Integer] =>
              call.bind(args(0).asInstanceOf[Integer], args(1))
              null
            case "executeUpdate"                                                                                     =>
              call.executions.incrementAndGet()
              Integer.valueOf(0)
            case "getObject"                                                                                         =>
              val position = args(0).asInstanceOf[Integer]
              call.read(position)
              position
            case _ if method.getReturnType == java.lang.Boolean.TYPE                                                 => java.lang.Boolean.FALSE
            case _ if method.getReturnType == java.lang.Integer.TYPE                                                 => Integer.valueOf(0)
            case _                                                                                                   => null
          }
        },
      )
      .asInstanceOf[CallableStatement]
}
