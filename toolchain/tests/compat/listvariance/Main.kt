interface Animal {fun sound():String}
class Dog(val id:Int):Animal{override fun sound()="dog"+id}
fun inspect(a:List<Animal>)=a.map{it.sound()}
fun <T> identity(t:T)=t
fun main(){
    val dogs=mutableListOf(Dog(1))
    val animals: List<Animal> = dogs
    println(inspect(animals))
    dogs.add(Dog(2))
    println(inspect(animals))
    println(animals.size)
    val n=mutableListOf(1,2)
    val wide:List<Any?> = n
    val maybe:List<Int?> = n
    n.add(7)
    println(wide)
    println(maybe)
    println(maybe.first())
    val same=identity(n)
    same.removeAt(0)
    println(wide)
    val mixed=listOf(listOf(3),listOf(4))
    println(mixed)
    val copied=n.toList()
    n.add(8)
    println(copied)
    println(n)
}
