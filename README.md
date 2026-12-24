<!-- TITLE -->

# Email Slicer Using Java

Email Slicer is a simple command-line tool where the email address is provided as an input and the application returns the username and the domain of the email address as an output. It is written in Java 17 and makes use of the substring operation to slice the address.

<!-- BUILT WITH -->

## Built With

![Java][java-shield]
![Apache Maven][maven-shield]

<!-- EXAMPLE -->

## Example

Input:
```
Please enter your Email Id:
avimax37@gmail.com
```

Output:
```
Your username is:  avimax37
Your domain is:  gmail.com
```

Here we got **`avimax37`** as username and **`gmail.com`** as domain.

<!-- INSTALLATION -->

## Installation

Use the link to download a Java 17 JDK, for example Eclipse Temurin. Any OpenJDK 17 or later works.

[![Java][java-shield]][java-url]

Maven does not need to be installed. The Maven Wrapper in this repository (`mvnw`) downloads Apache Maven 3.10.3 on first use, so the first build needs access to Maven Central or a mirror of it.

[![Apache Maven][maven-shield]][maven-url]

Use the link to download IntelliJ IDEA.

[![IntelliJ IDEA][intellij-shield]][intellij-url]

Use the link to download Visual Studio Code.

[![Visual Studio Code][visual studio code-shield]][visual studio code-url]

<!-- USAGE -->

## Usage

Open a terminal, Command Prompt or Windows PowerShell in the project folder.

Build the project and run its tests:

```bash
# macOS and Linux
./mvnw verify

# Windows
.\mvnw.cmd verify
```

Run the tool and type an email address at the prompt:

```bash
java -jar target/email-slicer.jar
```

The address can also be piped in:

```bash
echo "avimax37@gmail.com" | java -jar target/email-slicer.jar
```

The tool reads only the first line of input and ignores command-line arguments. It exits with status `0` after printing a result, including for an address without `@`. It exits with status `1` and prints a message to standard error if there is no input, the input is not valid UTF-8, it cannot be read, or the output cannot be written.

**Note for Windows:** input and output are always UTF-8. A console that uses a legacy code page can garble non-ASCII characters; switching it to UTF-8 (for example with `chcp 65001`) may help. ASCII addresses are not affected.

VS Code or IntelliJ IDEA can also be used.

<!-- CODE -->

## Code

The source is in `src/main/java/io/github/avimax37/emailslicer/`. `Cli` handles the console and `Slicer` does the slicing.

So at first we are going to ask the user to enter the email that is to be sliced.

```java
console.println("Please enter your Email Id:");
console.flush();
```

The **`flush()`** call makes sure the prompt is visible before the program waits for input. We then read the bytes of the first line, up to the newline or the end of the input, and decode them as UTF-8.

```java
Optional<byte[]> bytes = readFirstLine(in);
line = decodeUtf8(bytes.get());
```

Next, **`trimWhitespace()`** removes any additional & unwanted spacing on both sides of the input string, so that we only have the email and not any unwanted spaces. This includes non-breaking spaces, which are common in pasted addresses and which Java's `strip()` and `trim()` keep.

```java
Optional<Slicer.Address> address = Slicer.slice(trimWhitespace(line));
```

**`Slicer.slice()`** checks if the input string contains **`@`** or not. If it contains **`@`**, then it is considered as a valid email id and it is sliced at the first **`@`**.

```java
int at = email.indexOf('@');
if (at < 0) {
    return Optional.empty();
}
return Optional.of(new Address(email.substring(0, at), email.substring(at + 1)));
```

Now, we print the **`username`** and **`domain`** to show the result.

```java
console.println("Your username is:  " + address.get().username());
console.println("Your domain is:  " + address.get().domain());
```

If the input string does not contain **`@`**, then it is considered as an invalid email id and the program prints a warning message.

```java
console.println("Please enter a valid Email Id.");
```

<!-- LOGIC -->

## Logic

Let's consider the input is **`avimax37@gmail.com`**. The **`indexOf('@')`** method finds that **`@`** is located at index **8**. So **`email.substring(0, 8)`** keeps the part before index **8** and discards the rest. This part is the **`username`**.

The **`domain`** is found in the same way: **`email.substring(9)`** keeps everything after the **`@`**.

<!-- LICENSE -->

## License

Distributed under the MIT License. See **`LICENSE.md`** for more information.

<!-- CONTACT -->

## Contact

Avinaba Bera

[![Twitter][twitter-shield]][twitter-url]
[![LinkedIn][linkedin-shield]][linkedin-url]

<!-- PROJECT LINKS -->

## Project Links

[![GitHub][github-shield]][github-url]

<!-- MARKDOWNS -->

[java-shield]: https://img.shields.io/badge/java-17-%23ED8B00.svg?style=for-the-badge&logo=openjdk&logoColor=white
[java-url]: https://adoptium.net/temurin/releases/?version=17

[maven-shield]: https://img.shields.io/badge/Apache%20Maven-C71A36?style=for-the-badge&logo=Apache%20Maven&logoColor=white
[maven-url]: https://maven.apache.org

[intellij-shield]: https://img.shields.io/badge/IntelliJ%20IDEA-000000.svg?style=for-the-badge&logo=intellij-idea&logoColor=white
[intellij-url]: https://www.jetbrains.com/idea/download

[visual studio code-shield]: https://img.shields.io/badge/Visual%20Studio%20Code-0078d7.svg?style=for-the-badge&logo=visual-studio-code&logoColor=white
[visual studio code-url]: https://code.visualstudio.com/download

[twitter-shield]: https://img.shields.io/badge/Twitter-%231DA1F2.svg?style=for-the-badge&logo=Twitter&logoColor=white
[twitter-url]: https://twitter.com/IainSchneider

[linkedin-shield]: https://img.shields.io/badge/linkedin-%230077B5.svg?style=for-the-badge&logo=linkedin&logoColor=white
[linkedin-url]: https://www.linkedin.com/in/avinaba-bera

[github-shield]: https://img.shields.io/badge/github-%23121011.svg?style=for-the-badge&logo=github&logoColor=white
[github-url]: https://github.com/avimax37/email-slicer-python
