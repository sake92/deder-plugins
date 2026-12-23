package ba.sake.deder.header

/** License notices written as headers, keyed by SPDX identifier. */
private[header] object Licenses {

  /** A license notice and the prefix of its copyright line ("Copyright", "Copyright (c)", ...). */
  final case class Notice(copyrightPrefix: String, text: String)

  private val apache2 =
    """Licensed under the Apache License, Version 2.0 (the "License");
      |you may not use this file except in compliance with the License.
      |You may obtain a copy of the License at
      |
      |    http://www.apache.org/licenses/LICENSE-2.0
      |
      |Unless required by applicable law or agreed to in writing, software
      |distributed under the License is distributed on an "AS IS" BASIS,
      |WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
      |See the License for the specific language governing permissions and
      |limitations under the License.""".stripMargin

  private val mit =
    """Permission is hereby granted, free of charge, to any person obtaining a copy of
      |this software and associated documentation files (the "Software"), to deal in
      |the Software without restriction, including without limitation the rights to
      |use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
      |the Software, and to permit persons to whom the Software is furnished to do so,
      |subject to the following conditions:
      |
      |The above copyright notice and this permission notice shall be included in all
      |copies or substantial portions of the Software.
      |
      |THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
      |IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS
      |FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
      |COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER
      |IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN
      |CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.""".stripMargin

  private val bsdConditions12 =
    """Redistribution and use in source and binary forms, with or without
      |modification, are permitted provided that the following conditions are met:
      |
      |1. Redistributions of source code must retain the above copyright notice, this
      |   list of conditions and the following disclaimer.
      |
      |2. Redistributions in binary form must reproduce the above copyright notice,
      |   this list of conditions and the following disclaimer in the documentation
      |   and/or other materials provided with the distribution.""".stripMargin

  private val bsdCondition3 =
    """3. Neither the name of the copyright holder nor the names of its
      |   contributors may be used to endorse or promote products derived from
      |   this software without specific prior written permission.""".stripMargin

  private val bsdDisclaimer =
    """THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
      |AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
      |IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
      |DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE
      |FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
      |DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR
      |SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER
      |CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY,
      |OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE
      |OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.""".stripMargin

  private val mpl2 =
    """This Source Code Form is subject to the terms of the Mozilla Public
      |License, v. 2.0. If a copy of the MPL was not distributed with this
      |file, You can obtain one at https://mozilla.org/MPL/2.0/.""".stripMargin

  /** The notice the FSF recommends, e.g. for `licenseName` "GNU General Public License". */
  private def gnu(licenseName: String, orLater: Boolean): String = {
    val version =
      if orLater then """the Free Software Foundation, either version 3 of the License, or
          |(at your option) any later version.""".stripMargin
      else "the Free Software Foundation, version 3 of the License."
    s"""This program is free software: you can redistribute it and/or modify
       |it under the terms of the $licenseName as published by
       |$version
       |
       |This program is distributed in the hope that it will be useful,
       |but WITHOUT ANY WARRANTY; without even the implied warranty of
       |MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
       |$licenseName for more details.
       |
       |You should have received a copy of the $licenseName
       |along with this program.  If not, see <https://www.gnu.org/licenses/>.""".stripMargin
  }

  private val gpl = "GNU General Public License"
  private val lgpl = "GNU Lesser General Public License"
  private val agpl = "GNU Affero General Public License"

  val builtIn: Map[String, Notice] = Map(
    "Apache-2.0" -> Notice("Copyright", apache2),
    "MIT" -> Notice("Copyright (c)", mit),
    "BSD-2-Clause" -> Notice("Copyright (c)", s"$bsdConditions12\n\n$bsdDisclaimer"),
    "BSD-3-Clause" -> Notice("Copyright (c)", s"$bsdConditions12\n\n$bsdCondition3\n\n$bsdDisclaimer"),
    "MPL-2.0" -> Notice("Copyright", mpl2),
    "GPL-3.0-or-later" -> Notice("Copyright (C)", gnu(gpl, orLater = true)),
    "GPL-3.0-only" -> Notice("Copyright (C)", gnu(gpl, orLater = false)),
    "LGPL-3.0-or-later" -> Notice("Copyright (C)", gnu(lgpl, orLater = true)),
    "LGPL-3.0-only" -> Notice("Copyright (C)", gnu(lgpl, orLater = false)),
    "AGPL-3.0-or-later" -> Notice("Copyright (C)", gnu(agpl, orLater = true)),
    "AGPL-3.0-only" -> Notice("Copyright (C)", gnu(agpl, orLater = false))
  )
}
