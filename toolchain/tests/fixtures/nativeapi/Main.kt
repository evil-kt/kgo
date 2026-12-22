import go.bytes.toUpper
import go.fmt.sprintf
import go.sort.ints
import go.strconv.atoi
import go.strings.cut
import go.strings.fields
import go.strings.join

fun main(){
    val data=intArrayOf(3,2,1)
    ints(data)
    check(data.contentEquals(intArrayOf(1,2,3)))
    val buf=byteArrayOf(1,2)
    val shared=touch(buf)
    check(buf[0].toInt()==7)
    shared[1]=9u
    check(buf[1].toInt()==9)
    val (part,failed)=readPartial()
    check(part.decodeToString()=="part")
    check(isPartial(failed))
    val (value,problem)=partial()
    check(value==31 && problem?.message=="incomplete")
    check(atoi("17").first==17)
    check(atoi("bad").second!=null)
    val (before,after,found)=cut("left:right",":")
    check(found && before=="left" && after=="right")
    val text=join(fields("hello    Kotlin/Go"), ":")
    println(sprintf("%s %d",text,value))
    println(toUpper("mixgo".encodeToByteArray()).decodeToString())
}
