package example

import caliban.*
import caliban.schema.Schema.auto.*
import caliban.schema.ArgBuilder.auto.*
import example.gql.Users
import example.gql.Operations.Query
import example.gql.Types.*
import zio.*

object Main extends ZIOAppDefault {

  // Client: a query built from the generated Users client
  private val userQuery = Users.Query.user("42")(Users.User.id ~ Users.User.name)

  // Server: the generated Books schema types, implemented
  private val book = Book("978-0", "Deder in Action", Some(321))
  private val api = graphQL(
    RootResolver(
      Query(books = ZIO.succeed(List(book)), book = args => ZIO.succeed(Option.when(args.isbn == book.isbn)(book)))
    )
  )

  def run =
    for {
      _ <- Console.printLine(s"Client query: ${userQuery.toGraphQL().query}")
      interpreter <- api.interpreter
      result <- interpreter.execute("""{ book(isbn: "978-0") { title pages } }""")
      _ <- Console.printLine(s"Server result: ${result.data}")
    } yield ()
}
