$version: "2"

namespace example.hello

use alloy#simpleRestJson

@simpleRestJson
service HelloWorldService {
  version: "1.0.0"
  operations: [Hello]
}

@http(method: "GET", uri: "/hello/{name}")
@readonly
operation Hello {
  input := {
    @httpLabel
    @required
    name: String
  }
  output := {
    @required
    message: String
  }
}
