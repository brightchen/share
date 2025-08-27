
# user management
For this practice, focus on play/manage olgame, so assume the users already created and granted all requirement permissions

in most online applications, the user should be login at beginning and assign the user-session, and then the user side should use user-session to identify the user for security. I will mimic this behavior but instead use database to keep the user-session <--> user-id, I assume generated session as format usersess-<userid>

# Game Session Management
- create session: assume all users grant create game session permission. when a user create a game, a game session allocated and this user automatically join this game. 
- If the user close/quit the game before anotehr player join, then this game was not started, and this game session will not saved
- If anotehr player joined, then the game started, then due to any reason the game not finished(any player quit/close/timeout). Then this game will set status as cancelled. And the player will cause this game cancelled will be recorded.
- If game got final result win/lose/draw, the result will be recorded
- while playing, both user-seesion-id and game-session-id is required to identify who send the request for which game instance

# state management
As this game is a pretty simple game, and each game instance was very limited. I think the state of playing this game can be managed by in-momoery database/cache such as Redis. State will be replicated to other nodes, and persistent periodically automatically by Redis.

# distribution/scale-out
there are probably typically have two types of distribution. One is sticky session which means the traffic of the player and its peer should always go to same node in whole ssion. Second way probably with serverless solutions which means data can come to any node in the cluster.
## sticky session
The game can be distributed by regions and nodes. A user will connect to a region by default. Then the user can automatically assigned to a node with some strategies(maybe use as less node as possible, namely, when one node reach to its capacity, then allocate to another new node).

As the client/server using websocket, which basically is long connection, so it is fine if connection was able to kept in whole session.
If somehow client disconnect, it should reconnect to same node to recover.
- If use k8s for manages these nodes, then can use Ingess controller(NGINX ) for manage the traffic, and use sticky session(by inject a cookie)
- Also need to consider how to handle when a node was not avilable or partitioned out in this case. Which will be discussed in stability section

## serverless 
As the data of each game was pretty small, ths solution may simplier and performance pretty good. When the request get to a node, server load data from local cache or distribute cache, then compute, save, and send response. see the state management section on how to manage state


# stability
As we save the state into distributed in-memory Redis cluster, so the state don't limit to a certain node. When a node not available(either partitioned out or service not available), System can remove this node and allocate a new node and set its virtual id same as the removed node. The new node then load the state from Redis cluster and recove the games.

# client server interface
For online service, there are typically use Restful API or websocket. Here don't discuss the pros and cons of them. Simplly from functional point of view, when a player played, the peer should be get notified and synchronized with the board. It's not easy to achieve this funcationality with Restful API. So choose websocket. 
Another approach is use hybrid mode, namely game management/state use Restful api while play game use websocket. For simplicity, easy to maintain/port. Choose websocket for game(other stuff like user management, can use Restful api)
