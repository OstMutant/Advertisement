# Web interface

[Headlamp](https://headlamp.dev/) shows the cluster in a browser: its objects, logs, a terminal in a
pod, and changes by hand. A change made there is not written to any file of the project.

It has no login, for local use only: the published port listens on this computer alone and the
cluster's pods are refused. Accepted risk, not verified: a web page open in a browser on this computer
may reach that port and so control the cluster.
